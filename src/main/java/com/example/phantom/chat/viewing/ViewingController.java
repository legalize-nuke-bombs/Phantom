package com.example.phantom.chat.viewing;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/chat/viewings")
public class ViewingController {

    private final ViewingService viewingService;

    public ViewingController(ViewingService viewingService) {
        this.viewingService = viewingService;
    }

    @PostMapping("/read")
    public void readChat(@AuthenticationPrincipal Long userId, @RequestBody @Valid ReadChatRequest request) {
        viewingService.readChat(userId, request);
    }

    @PostMapping("/reactions")
    public void postReaction(@AuthenticationPrincipal Long userId, @RequestBody @Valid PostReactionRequest request) {
        viewingService.postReaction(userId, request);
    }

    @DeleteMapping("/reactions")
    public void deleteReaction(@AuthenticationPrincipal Long userId, @RequestBody @Valid DeleteReactionRequest request) {
        viewingService.deleteReaction(userId, request);
    }
}
