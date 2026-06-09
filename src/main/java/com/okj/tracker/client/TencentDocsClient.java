package com.okj.tracker.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.okj.tracker.config.TencentDocsProperties;
import com.okj.tracker.service.SystemSettingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class TencentDocsClient {

    private final RestClient restClient;
    private final TencentDocsProperties properties;
    private final SystemSettingService systemSettingService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public record SheetRecord(String recordId, Map<String, Object> values) {}

    public List<SheetRecord> listRecords(String sheetId) {
        if (!systemSettingService.isSyncConfigured()) {
            log.warn("腾讯文档未配置，跳过同步");
            return List.of();
        }
        if (systemSettingService.isMcpConfigured()) {
            return listRecordsViaMcp(sheetId);
        }
        return listRecordsViaOpenApi(sheetId);
    }

    public void updateRecord(String sheetId, String recordId, Map<String, Object> values) {
        if (!systemSettingService.isSyncConfigured()) {
            return;
        }
        if (systemSettingService.isMcpConfigured()) {
            updateRecordViaMcp(sheetId, recordId, values);
        } else {
            updateRecordViaOpenApi(sheetId, recordId, values);
        }
    }

    public String addRecord(String sheetId, Map<String, Object> values) {
        if (!systemSettingService.isSyncConfigured()) {
            return null;
        }
        if (systemSettingService.isMcpConfigured()) {
            return addRecordViaMcp(sheetId, values);
        }
        return addRecordViaOpenApi(sheetId, values);
    }

    /**
     * 读取指定子表某列从 startRow 起的单元格文本（用于同步项目名称）。
     * 使用腾讯文档 MCP 的 sheet.get_cell_data（0-based 行列索引）。
     */
    public List<String> readColumnValues(String fileId, String sheetId, String column,
                                         int startRow, int maxRows) {
        if (fileId == null || fileId.isBlank()) {
            return List.of();
        }
        if (sheetId == null || sheetId.isBlank()) {
            return List.of();
        }
        String col = column == null || column.isBlank() ? "H" : column.trim().toUpperCase();
        int colIndex = columnLetterToIndex(col);
        int startRow0 = Math.max(startRow - 1, 0);
        int endRow0 = startRow0 + Math.max(maxRows, 1) - 1;

        if (systemSettingService.isMcpConfigured()) {
            List<String> viaSheet = trySheetGetCellData(fileId, sheetId, colIndex, startRow0, endRow0);
            if (!viaSheet.isEmpty()) {
                return viaSheet;
            }
            List<String> viaContent = tryMcpGetContent(fileId, col, startRow);
            if (!viaContent.isEmpty()) {
                return viaContent;
            }
        }
        if (properties.isOpenApiConfigured()) {
            String range = col + startRow + ":" + col + (startRow + Math.max(maxRows, 1) - 1);
            List<String> viaApi = tryOpenApiReadRange(fileId, sheetId + "!" + range);
            if (!viaApi.isEmpty()) {
                return viaApi;
            }
        }
        log.warn("无法读取列 {}，请检查 Token、file-id、sheet-id 及列/起始行配置", col);
        return List.of();
    }

    /** 按子表名称（如「电气」）从文档中解析 sheet_id */
    public java.util.Optional<String> resolveSheetIdByName(String fileId, String sheetName) {
        if (fileId == null || fileId.isBlank() || sheetName == null || sheetName.isBlank()) {
            return java.util.Optional.empty();
        }
        return listSheets(fileId).stream()
                .filter(s -> sheetName.equals(s.name()))
                .map(SheetInfo::id)
                .findFirst();
    }

    public List<SheetInfo> listSheets(String fileId) {
        if (!systemSettingService.isMcpConfigured() || fileId == null || fileId.isBlank()) {
            return List.of();
        }
        ObjectNode body = objectMapper.createObjectNode();
        body.put("file_id", fileId);
        JsonNode payload = extractMcpPayload(callMcpTool("sheet.get_sheet_info", body));
        if (payload == null) {
            return List.of();
        }
        JsonNode sheets = payload.path("sheets");
        if (!sheets.isArray()) {
            return List.of();
        }
        List<SheetInfo> result = new ArrayList<>();
        for (JsonNode sheet : sheets) {
            String id = sheet.path("sheet_id").asText("");
            String name = sheet.path("sheet_name").asText("");
            if (!id.isBlank() && !name.isBlank()) {
                result.add(new SheetInfo(id, name));
            }
        }
        return result;
    }

    public record SheetInfo(String id, String name) {}

    private List<String> trySheetGetCellData(String fileId, String sheetId,
                                             int colIndex, int startRow0, int endRow0) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("file_id", fileId);
        body.put("sheet_id", sheetId);
        body.put("start_row", startRow0);
        body.put("start_col", colIndex);
        body.put("end_row", endRow0);
        body.put("end_col", colIndex);
        body.put("return_csv", true);

        JsonNode response = callMcpTool("sheet.get_cell_data", body);
        String mcpError = extractMcpError(response);
        if (mcpError != null) {
            log.warn("sheet.get_cell_data 失败 (sheet_id={}): {}", sheetId, mcpError);
            return List.of();
        }

        JsonNode payload = extractMcpPayload(response);
        if (payload == null) {
            return List.of();
        }
        String payloadError = payload.path("error").asText("");
        if (!payloadError.isBlank()) {
            log.warn("sheet.get_cell_data 业务错误 (sheet_id={}): {}", sheetId, payloadError);
            return List.of();
        }

        String csv = payload.path("csv_data").asText("");
        if (!csv.isBlank()) {
            return parseCsvColumn(csv);
        }
        return parseCellsColumn(payload.path("cells"));
    }

    private List<String> parseCsvColumn(String csv) {
        List<String> result = new ArrayList<>();
        for (String line : csv.split("\\r?\\n")) {
            String value = line.trim();
            if (!value.isEmpty() && !value.matches("-+")) {
                result.add(value);
            }
        }
        return result;
    }

    private List<String> parseCellsColumn(JsonNode cells) {
        if (!cells.isArray() || cells.isEmpty()) {
            return List.of();
        }
        List<JsonNode> sorted = new ArrayList<>();
        cells.forEach(sorted::add);
        sorted.sort(java.util.Comparator.comparingInt(n -> n.path("row").asInt(0)));
        List<String> result = new ArrayList<>();
        for (JsonNode cell : sorted) {
            String value = cell.path("string_value").asText("").trim();
            if (value.isEmpty() && cell.has("number_value")) {
                value = cell.path("number_value").asText("").trim();
            }
            if (!value.isEmpty()) {
                result.add(value);
            }
        }
        return result;
    }

    private JsonNode extractMcpPayload(JsonNode response) {
        if (response == null || response.isNull()) {
            return null;
        }
        JsonNode structured = response.path("result").path("structuredContent");
        if (!structured.isMissingNode() && !structured.isNull()) {
            return structured;
        }
        JsonNode content = response.path("result").path("content");
        if (content.isArray() && !content.isEmpty()) {
            String text = content.get(0).path("text").asText("");
            if (!text.isBlank()) {
                try {
                    return objectMapper.readTree(text);
                } catch (Exception e) {
                    log.debug("MCP 响应文本非 JSON: {}", e.getMessage());
                }
            }
        }
        return response.path("result");
    }

    private String extractMcpError(JsonNode response) {
        if (response == null || !response.has("error")) {
            return null;
        }
        return response.path("error").path("message").asText("腾讯文档 MCP 调用失败");
    }

    private List<String> tryMcpGetContent(String fileId, String column, int startRow) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("file_id", fileId);
        JsonNode response = callMcpTool("get_content", body);
        JsonNode contentNode = response.path("result").path("content");
        if (contentNode.isArray() && !contentNode.isEmpty()) {
            String text = contentNode.get(0).path("text").asText("");
            return parseColumnFromTextContent(text, column, startRow);
        }
        String content = response.path("result").path("content").asText("");
        if (!content.isBlank()) {
            return parseColumnFromTextContent(content, column, startRow);
        }
        return List.of();
    }

    private List<String> tryOpenApiReadRange(String fileId, String sheetRange) {
        try {
            String encodedRange = java.net.URLEncoder.encode(sheetRange, java.nio.charset.StandardCharsets.UTF_8);
            String url = "https://docs.qq.com/openapi/sheetbook/v2/" + fileId + "/values/" + encodedRange;
            JsonNode response = restClient.get()
                    .uri(url)
                    .header("Access-Token", properties.getAccessToken())
                    .header("Client-Id", properties.getClientId())
                    .header("Open-Id", properties.getOpenId())
                    .retrieve()
                    .body(JsonNode.class);
            return parseRangeValues(response);
        } catch (Exception e) {
            log.debug("OpenAPI 读取范围失败: {}", e.getMessage());
            return List.of();
        }
    }

    private List<String> parseRangeValues(JsonNode node) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        JsonNode content = node.path("result").path("content");
        if (content.isArray() && !content.isEmpty()) {
            String text = content.get(0).path("text").asText("");
            try {
                node = objectMapper.readTree(text);
            } catch (Exception ignored) {
            }
        }
        JsonNode values = findValuesNode(node);
        if (values == null || !values.isArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (JsonNode row : values) {
            result.add(extractCellText(row));
        }
        return result;
    }

    private JsonNode findValuesNode(JsonNode node) {
        if (node == null) {
            return null;
        }
        for (String path : List.of("values", "data.values", "data.valueRange.values",
                "result.values", "content.values", "valueRange.values")) {
            JsonNode found = node;
            for (String part : path.split("\\.")) {
                found = found.path(part);
            }
            if (found.isArray() && !found.isEmpty()) {
                return found;
            }
        }
        if (node.isArray()) {
            return node;
        }
        return null;
    }

    private String extractCellText(JsonNode row) {
        if (row == null || row.isNull()) {
            return "";
        }
        if (row.isTextual() || row.isNumber() || row.isBoolean()) {
            return row.asText("").trim();
        }
        if (row.isArray() && !row.isEmpty()) {
            return extractCellText(row.get(0));
        }
        if (row.has("text")) {
            return row.path("text").asText("").trim();
        }
        return row.asText("").trim();
    }

    /** 从 get_content 返回的文本/Markdown 表格中尝试提取指定列 */
    static List<String> parseColumnFromTextContent(String text, String column, int startRow) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        int colIndex = columnLetterToIndex(column);
        List<String> result = new ArrayList<>();
        String[] lines = text.split("\\r?\\n");
        int dataRow = 1;
        for (String line : lines) {
            if (line.isBlank() || !line.contains("|")) {
                continue;
            }
            String[] cells = line.split("\\|");
            List<String> trimmed = new ArrayList<>();
            for (String cell : cells) {
                String v = cell.trim();
                if (!v.isEmpty()) {
                    trimmed.add(v);
                }
            }
            if (trimmed.size() <= colIndex) {
                dataRow++;
                continue;
            }
            if (dataRow >= startRow) {
                String value = trimmed.get(colIndex).trim();
                if (!value.isEmpty() && !value.matches("-+")) {
                    result.add(value);
                }
            }
            dataRow++;
        }
        return result;
    }

    static int columnLetterToIndex(String column) {
        int index = 0;
        for (char c : column.toUpperCase().toCharArray()) {
            index = index * 26 + (c - 'A' + 1);
        }
        return index - 1;
    }

    private List<SheetRecord> listRecordsViaMcp(String sheetId) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("file_id", effectiveFileId());
        body.put("sheet_id", sheetId);
        body.put("offset", 0);
        body.put("limit", 100);

        JsonNode response = callMcpTool("smartsheet.list_records", body);
        return parseRecords(response);
    }

    private List<SheetRecord> listRecordsViaOpenApi(String sheetId) {
        ObjectNode body = objectMapper.createObjectNode();
        ObjectNode getRecords = body.putObject("getRecords");
        getRecords.put("offset", 0);
        getRecords.put("limit", 100);

        String url = properties.getOpenapiBaseUrl() + "/files/" + effectiveFileId()
                + "/sheets/" + sheetId;
        JsonNode response = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Access-Token", properties.getAccessToken())
                .header("Client-Id", properties.getClientId())
                .header("Open-Id", properties.getOpenId())
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        if (response == null) {
            return List.of();
        }
        JsonNode recordsNode = response.path("data").path("getRecords").path("records");
        return parseRecordsArray(recordsNode);
    }

    private void updateRecordViaMcp(String sheetId, String recordId, Map<String, Object> values) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("file_id", effectiveFileId());
        body.put("sheet_id", sheetId);
        ArrayNode records = body.putArray("records");
        ObjectNode record = records.addObject();
        record.put("record_id", recordId);
        record.set("values", objectMapper.valueToTree(values));
        callMcpTool("smartsheet.update_records", body);
    }

    private void updateRecordViaOpenApi(String sheetId, String recordId, Map<String, Object> values) {
        ObjectNode body = objectMapper.createObjectNode();
        ObjectNode updateRecords = body.putObject("updateRecords");
        ArrayNode records = updateRecords.putArray("records");
        ObjectNode record = records.addObject();
        record.put("recordID", recordId);
        record.set("values", objectMapper.valueToTree(values));

        String url = properties.getOpenapiBaseUrl() + "/files/" + effectiveFileId()
                + "/sheets/" + sheetId;
        restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Access-Token", properties.getAccessToken())
                .header("Client-Id", properties.getClientId())
                .header("Open-Id", properties.getOpenId())
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private String addRecordViaMcp(String sheetId, Map<String, Object> values) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("file_id", effectiveFileId());
        body.put("sheet_id", sheetId);
        ArrayNode records = body.putArray("records");
        ObjectNode record = records.addObject();
        record.set("values", objectMapper.valueToTree(values));
        JsonNode response = callMcpTool("smartsheet.add_records", body);
        return response.path("records").path(0).path("record_id").asText(null);
    }

    private String addRecordViaOpenApi(String sheetId, Map<String, Object> values) {
        ObjectNode body = objectMapper.createObjectNode();
        ObjectNode addRecords = body.putObject("addRecords");
        ArrayNode records = addRecords.putArray("records");
        ObjectNode record = records.addObject();
        record.set("values", objectMapper.valueToTree(values));

        String url = properties.getOpenapiBaseUrl() + "/files/" + effectiveFileId()
                + "/sheets/" + sheetId;
        JsonNode response = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Access-Token", properties.getAccessToken())
                .header("Client-Id", properties.getClientId())
                .header("Open-Id", properties.getOpenId())
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        if (response == null) {
            return null;
        }
        return response.path("data").path("addRecords").path("records").path(0)
                .path("recordID").asText(null);
    }

    private JsonNode callMcpTool(String toolName, ObjectNode arguments) {
        ObjectNode request = objectMapper.createObjectNode();
        request.put("jsonrpc", "2.0");
        request.put("id", 1);
        request.put("method", "tools/call");
        ObjectNode params = request.putObject("params");
        params.put("name", toolName);
        params.set("arguments", arguments);

        try {
            return restClient.post()
                    .uri(properties.getMcpBaseUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", effectiveToken())
                    .body(request)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (Exception e) {
            log.error("腾讯文档 MCP 调用失败: {}", toolName, e);
            return objectMapper.createObjectNode();
        }
    }

    private String effectiveFileId() {
        return systemSettingService.getEffectiveFileId();
    }

    private String effectiveToken() {
        return systemSettingService.getEffectiveToken();
    }

    private List<SheetRecord> parseRecords(JsonNode mcpResponse) {
        JsonNode content = mcpResponse.path("result").path("content");
        if (content.isArray() && !content.isEmpty()) {
            String text = content.get(0).path("text").asText("");
            try {
                JsonNode parsed = objectMapper.readTree(text);
                return parseRecordsArray(parsed.path("records"));
            } catch (Exception e) {
                log.debug("MCP 响应非 JSON 文本，尝试直接解析");
            }
        }
        return parseRecordsArray(mcpResponse.path("result").path("records"));
    }

    private List<SheetRecord> parseRecordsArray(JsonNode recordsNode) {
        List<SheetRecord> result = new ArrayList<>();
        if (!recordsNode.isArray()) {
            return result;
        }
        for (JsonNode node : recordsNode) {
            String recordId = node.path("recordID").asText(node.path("record_id").asText(null));
            Map<String, Object> values = new HashMap<>();
            JsonNode valuesNode = node.path("values");
            valuesNode.fields().forEachRemaining(entry ->
                    values.put(entry.getKey(), extractCellValue(entry.getValue())));
            result.add(new SheetRecord(recordId, values));
        }
        return result;
    }

    static Object extractCellValue(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual() || node.isNumber() || node.isBoolean()) {
            return node.asText();
        }
        if (node.isArray() && !node.isEmpty()) {
            JsonNode first = node.get(0);
            if (first.has("text")) {
                return first.path("text").asText();
            }
            if (first.has("type") && "text".equals(first.path("type").asText())) {
                return first.path("text").asText();
            }
        }
        return node.toString();
    }
}
