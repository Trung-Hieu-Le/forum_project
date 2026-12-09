package com.forum.search;

import com.forum.shared.error.DuplicateResourceException;
import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.web.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/search")
@RequiredArgsConstructor
class SearchAdminController {

    private final SearchReindexer reindexer;
    private final MessageUtil messageUtil;

    /** Rebuilds the index from the database. Runs in the background; 409 if one is already running. */
    @PostMapping("/reindex")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse> reindex() {
        if (!reindexer.start()) {
            throw new DuplicateResourceException("search.reindex.running");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
            .body(ApiResponse.success(messageUtil.getMessage("search.reindex.started", null)));
    }
}
