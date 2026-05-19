package com.rmfbackend.client.openrmf;

import com.rmfbackend.client.openrmf.dto.request.TaskRequestDto;
import com.rmfbackend.client.openrmf.dto.response.SimpleResponseDto;
import com.rmfbackend.client.openrmf.dto.response.TaskDispatchResponseDto;
import com.rmfbackend.client.openrmf.dto.response.TaskEventLogDto;
import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import java.util.List;
import java.util.Map;

public interface OpenRmfClient {

    TaskDispatchResponseDto dispatchTask(TaskRequestDto request);

    TaskStateDto getTaskState(String taskId);

    List<TaskStateDto> listTasks(Map<String, String> queryParams);

    SimpleResponseDto cancelTask(String taskId, List<String> labels);

    TaskEventLogDto getTaskLog(String taskId, Long fromMillis, Long toMillis);
}
