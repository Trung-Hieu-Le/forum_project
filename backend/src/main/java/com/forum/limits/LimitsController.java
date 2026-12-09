package com.forum.limits;

import com.forum.comment.Comment;
import com.forum.shared.web.ApiResponse;
import com.forum.thread.ForumThread;
import com.forum.topic.Topic;
import com.forum.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Publishes the value rules (min/max length, phone pattern) so the frontend validates with the same numbers
 * as the server. The entities own the rules (they describe the columns); this class only reports them.
 * Public on purpose: these are the numbers a user sees in {@code maxlength} and error messages anyway.
 */
@RestController
@RequestMapping("/api/limits")
class LimitsController {

    private static final Map<String, Object> LIMITS = build();

    @GetMapping
    public ResponseEntity<ApiResponse> limits() {
        return ResponseEntity.ok(ApiResponse.success("Success", LIMITS));
    }

    static Map<String, Object> build() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("username", range(User.USERNAME_MIN, User.USERNAME_MAX));
        m.put("fullname", range(User.FULLNAME_MIN, User.FULLNAME_MAX));
        m.put("password", range(User.PASSWORD_MIN, User.PASSWORD_MAX));
        m.put("phonePattern", User.PHONE_REGEX);
        m.put("avatarUrl", range(0, User.AVATAR_URL_MAX));
        m.put("threadTitle", range(ForumThread.TITLE_MIN, ForumThread.TITLE_MAX));
        m.put("threadBody", range(ForumThread.BODY_MIN, ForumThread.BODY_MAX));
        m.put("commentBody", range(Comment.BODY_MIN, Comment.BODY_MAX));
        m.put("topicName", range(0, Topic.NAME_MAX));
        m.put("topicDescription", range(0, Topic.DESCRIPTION_MAX));
        m.put("topicIcon", range(0, Topic.ICON_MAX));
        return m;
    }

    private static Map<String, Integer> range(int min, int max) {
        return Map.of("min", min, "max", max);
    }
}
