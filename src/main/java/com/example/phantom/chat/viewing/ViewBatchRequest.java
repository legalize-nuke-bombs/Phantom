package com.example.phantom.chat.viewing;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class ViewBatchRequest {
    @NotNull
    private UUID chatId;

    @NotNull
    private List<@NotNull Long> messageIds;
}
