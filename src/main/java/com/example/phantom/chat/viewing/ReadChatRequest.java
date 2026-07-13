package com.example.phantom.chat.viewing;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class ReadChatRequest {
    @NotNull
    private UUID chatId;
}
