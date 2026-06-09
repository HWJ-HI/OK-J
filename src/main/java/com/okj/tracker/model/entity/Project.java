package com.okj.tracker.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "projects")
@Getter
@Setter
@NoArgsConstructor
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_type_id")
    private ProjectType projectType;

    @Column(nullable = false, length = 256)
    private String name;

    /** 对应在线表格中的行号，便于去重 */
    private Integer sourceRow;

    @Column(length = 64)
    private String region;

    @Column(length = 64)
    private String managerName;

    @Column(length = 512)
    private String remark;

    /** 腾讯文档记录 ID，用于双向同步 */
    @Column(length = 64)
    private String tencentRecordId;

    @Column(length = 64)
    private String tencentSheetId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant syncedAt;
}
