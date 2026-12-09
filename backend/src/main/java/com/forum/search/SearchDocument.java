package com.forum.search;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.time.LocalDateTime;

@Document(indexName = "forum_search")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SearchDocument {
    
    @Id
    private String id; // "thread-{id}" or "comment-{id}"
    
    @Field(type = FieldType.Keyword)
    private String type; // THREAD or COMMENT
    
    @Field(type = FieldType.Long)
    private Long threadId;
    
    @Field(type = FieldType.Long)
    private Long commentId;
    
    @Field(type = FieldType.Text, analyzer = "standard")
    private String title; // Only for threads
    
    @Field(type = FieldType.Text, analyzer = "standard")
    private String body; // Plain text, HTML stripped
    
    @Field(type = FieldType.Text)
    private String authorUsername;
    
    @Field(type = FieldType.Long)
    private Long authorId;
    
    @Field(type = FieldType.Keyword)
    private String topicName; // Only for threads
    
    @Field(type = FieldType.Keyword)
    private String visibility; // PUBLIC or PRIVATE
    
    @Field(type = FieldType.Long)
    private Long ownerId; // ForumThread owner or comment author
    
    @Field(type = FieldType.Keyword)
    private String status; // ACTIVE, DELETED for threads
    
    @Field(type = FieldType.Boolean)
    private Boolean visible; // For comments
    
    @Field(type = FieldType.Boolean)
    private Boolean deleted; // For comments
    
    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second_millis)
    /** UTC wall clock; kept as LocalDateTime so the existing index mapping does not change. */
    private LocalDateTime createdAt;
}
