package com.example.phantom.game;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Getter
@Setter
public class GameInitRequest {
    @NotNull
    @Schema(description = """
            Possible fields
            bet
            caseName
            percent
            """)
    private Map<String, String> data;
}
