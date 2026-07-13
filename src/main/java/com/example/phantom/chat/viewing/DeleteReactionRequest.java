package com.example.phantom.chat.viewing;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeleteReactionRequest {
    @NotNull
    private Long messageId;
}
