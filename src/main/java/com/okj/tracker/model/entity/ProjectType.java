package com.okj.tracker.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "project_types")
@Getter
@Setter
@NoArgsConstructor
public class ProjectType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 类型名称，如：电气、水泵、机械 */
    @Column(nullable = false, unique = true, length = 64)
    private String name;

    /** 腾讯文档 file-id，为空则使用 application.yml 全局配置 */
    @Column(length = 128)
    private String fileId;

    /** 子表 tab= 后面的 ID */
    @Column(nullable = false, length = 64)
    private String sheetId;

    /** 项目名称所在列，默认 H */
    @Column(nullable = false, length = 8)
    private String nameColumn = "H";

    /** 从第几行开始读取（含），默认 5 */
    @Column(nullable = false)
    private int startRow = 5;

    /** 最多读取行数 */
    @Column(nullable = false)
    private int maxRows = 500;

    @Column(nullable = false)
    private int sortOrder = 0;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
