package com.rmfbackend.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

@Configuration
@EnableConfigurationProperties({OpenRmfProperties.class, SchedulerProperties.class, PhaseRoleMappingProperties.class})
public class WebClientConfig {

    /**
     * Spring MVC / 기본용 ObjectMapper (camelCase, record 파라미터 이름 지원).
     * @Primary 로 type 기반 inject 의 디폴트.
     */
    @Bean
    @Primary
    public ObjectMapper defaultObjectMapper() {
        ObjectMapper om = new ObjectMapper();
        om.registerModule(new JavaTimeModule());
        om.registerModule(new ParameterNamesModule());
        om.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        om.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return om;
    }

    /**
     * RMF wire format (snake_case) 전용. @Qualifier("rmfObjectMapper") 로만 inject.
     */
    @Bean(name = "rmfObjectMapper")
    public ObjectMapper rmfObjectMapper() {
        ObjectMapper om = new ObjectMapper();
        om.setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        om.registerModule(new JavaTimeModule());
        om.registerModule(new ParameterNamesModule());
        om.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        om.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return om;
    }

    @Bean(name = "rmfHttpClient")
    public WebClient rmfHttpClient(OpenRmfProperties props,
                                   @org.springframework.beans.factory.annotation.Qualifier("rmfObjectMapper")
                                   ObjectMapper objectMapper) {
        HttpClient httpClient = HttpClient.create()
            .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, props.getConnectTimeoutMs())
            .responseTimeout(Duration.ofMillis(props.getResponseTimeoutMs()))
            .doOnConnected(conn ->
                conn.addHandlerLast(new ReadTimeoutHandler(props.getTotalTimeoutMs(), TimeUnit.MILLISECONDS))
                    .addHandlerLast(new WriteTimeoutHandler(props.getTotalTimeoutMs(), TimeUnit.MILLISECONDS)));

        WebClient.Builder builder = WebClient.builder()
            .baseUrl(props.getBaseUrl())
            .clientConnector(new ReactorClientHttpConnector(httpClient))
            .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
            .codecs(c -> {
                c.defaultCodecs().maxInMemorySize(props.getMaxInMemoryBytes());
                c.defaultCodecs().jackson2JsonEncoder(
                    new org.springframework.http.codec.json.Jackson2JsonEncoder(objectMapper, MediaType.APPLICATION_JSON));
                c.defaultCodecs().jackson2JsonDecoder(
                    new org.springframework.http.codec.json.Jackson2JsonDecoder(objectMapper, MediaType.APPLICATION_JSON));
            });

        if (StringUtils.hasText(props.getToken())) {
            builder.filter(authFilter(props.getToken()));
        }

        return builder.build();
    }

    private ExchangeFilterFunction authFilter(String token) {
        return ExchangeFilterFunction.ofRequestProcessor(req ->
            reactor.core.publisher.Mono.just(
                org.springframework.web.reactive.function.client.ClientRequest.from(req)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .build()));
    }
}
