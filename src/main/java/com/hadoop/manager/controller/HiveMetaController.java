package com.hadoop.manager.controller;

import com.hadoop.manager.service.HiveMetaService;
import com.hadoop.manager.util.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/hive")
@RequiredArgsConstructor
public class HiveMetaController {

    private final HiveMetaService hiveMetaService;

    @GetMapping("/databases")
    public ApiResponse<List<Map<String, String>>> getDatabases() {
        return ApiResponse.success(hiveMetaService.getDatabases());
    }

    @GetMapping("/{database}/tables")
    public ApiResponse<List<Map<String, String>>> getTables(@PathVariable String database) {
        return ApiResponse.success(hiveMetaService.getTables(database));
    }

    @GetMapping("/{database}/tables/{table}/columns")
    public ApiResponse<List<Map<String, String>>> getColumns(
            @PathVariable String database, @PathVariable String table) {
        return ApiResponse.success(hiveMetaService.getColumns(database, table));
    }

    @GetMapping("/{database}/tables/{table}/preview")
    public ApiResponse<List<Map<String, Object>>> previewData(
            @PathVariable String database, @PathVariable String table,
            @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.success(hiveMetaService.previewData(database, table, limit));
    }
}
