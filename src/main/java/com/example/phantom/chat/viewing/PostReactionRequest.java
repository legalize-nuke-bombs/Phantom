package com.example.phantom.chat.viewing;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PostReactionRequest {
    @NotNull
    @Size(min = 2, max = 2)
    private String reaction;

    @NotNull
    private Long messageId;
}
