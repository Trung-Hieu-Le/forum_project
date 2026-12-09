package com.forum.search;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.shared.web.PageableFactory;
import com.forum.shared.web.PaginationConstants;
import com.forum.thread.ThreadPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
@Slf4j
class SearchController {
    
    private final SearchService searchService;
    private final ThreadPolicy threadPolicy;
    private final MessageUtil messageUtil;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> search(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String type,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        Long userId = SecurityUtils.getCurrentUserId();
        boolean isStaff = threadPolicy.isStaff(userId);
        
        Pageable pageable = PageableFactory.of(page, size);
        Page<SearchResultResponse> results = searchService.search(q, type, userId, isStaff, pageable);
        
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("search.success", null),
            results
        ));
    }
}
