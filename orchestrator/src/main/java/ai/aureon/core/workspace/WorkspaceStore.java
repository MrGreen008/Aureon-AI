package ai.aureon.core.workspace;

import static ai.aureon.core.workspace.WorkspaceValues.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class WorkspaceStore {
    private final JdbcClient db;
    private final WorkspaceJson json;

    WorkspaceStore(JdbcClient db, WorkspaceJson json) {
        this.db = db;
        this.json = json;
    }

    @Transactional
    Map<String, Object> upload(UUID owner, String fileName, String type, byte[] contents) {
        lockOwner(owner);
        var usage = db.sql("SELECT count(*) AS files, COALESCE(sum(octet_length(contents)),0) AS bytes FROM evidence_documents WHERE owner_id=:owner")
                .param("owner", owner).query((rs, row) -> new long[]{rs.getLong("files"), rs.getLong("bytes")}).single();
        if (usage[0] >= 30 || usage[1] + contents.length > 100L * 1024 * 1024) {
            throw problem(HttpStatus.TOO_MANY_REQUESTS, "evidence_limit", "Remove an existing upload before adding more evidence.");
        }
        UUID id = UUID.randomUUID();
        db.sql("INSERT INTO evidence_documents(id, owner_id, file_name, media_type, contents) VALUES(:id,:owner,:name,:type,:body)")
                .param("id", id).param("owner", owner).param("name", fileName).param("type", type).param("body", contents).update();
        return document(owner, id);
    }

    Map<String, Object> document(UUID owner, UUID id) {
        return db.sql("""
                SELECT id,file_name,media_type,octet_length(contents) AS size,created_at
                FROM evidence_documents WHERE id=:id AND owner_id=:owner
                """).param("id", id).param("owner", owner)
                .query((rs, row) -> Map.<String, Object>of("id", id, "fileName", rs.getString("file_name"),
                        "mediaType", rs.getString("media_type"), "sizeBytes", rs.getLong("size"), "createdAt", instant(rs, "created_at")))
                .optional().orElseThrow(WorkspaceValues::missing);
    }

    List<Map<String, Object>> evidence(UUID owner) {
        return db.sql("""
                SELECT id,file_name,media_type,octet_length(contents) AS size,created_at FROM evidence_documents
                WHERE owner_id=:owner ORDER BY created_at DESC,id DESC
                """).param("owner", owner)
                .query((rs, row) -> Map.<String, Object>of("id", rs.getObject("id", UUID.class), "fileName", rs.getString("file_name"),
                        "mediaType", rs.getString("media_type"), "sizeBytes", rs.getLong("size"), "createdAt", instant(rs, "created_at"))).list();
    }

    FileData file(UUID owner, UUID id) {
        return db.sql("SELECT media_type,contents FROM evidence_documents WHERE id=:id AND owner_id=:owner")
                .param("id", id).param("owner", owner)
                .query((rs, row) -> new FileData(rs.getString("media_type"), rs.getBytes("contents")))
                .optional().orElseThrow(WorkspaceValues::missing);
    }

    @Transactional
    void deleteDocument(UUID owner, UUID id) {
        lockOwner(owner);
        document(owner, id);
        // Cases can contain actions copied from a result based on this document.
        db.sql("""
                UPDATE saved_cases SET actions='{"items":[]}',source_request_id=NULL,revision=revision+1,updated_at=CURRENT_TIMESTAMP,
                    document_ids=array_remove(document_ids,:id)
                WHERE owner_id=:owner AND source_request_id IN (
                    SELECT id FROM workflow_requests WHERE owner_id=:owner AND :id=ANY(document_ids))
                """).param("owner", owner).param("id", id).update();
        db.sql("""
                UPDATE saved_cases SET document_ids=array_remove(document_ids,:id),revision=revision+1,updated_at=CURRENT_TIMESTAMP
                WHERE owner_id=:owner AND :id=ANY(document_ids)
                """).param("owner", owner).param("id", id).update();
        db.sql("DELETE FROM workflow_requests WHERE owner_id=:owner AND :id=ANY(document_ids)")
                .param("owner", owner).param("id", id).update();
        db.sql("DELETE FROM evidence_documents WHERE id=:id AND owner_id=:owner").param("owner", owner).param("id", id).update();
    }

    @Transactional
    UUID queue(UUID owner, String key, String input, List<UUID> docs, String language, UUID caseId) {
        lockOwner(owner);
        String fingerprint = fingerprint(List.of(input == null ? "" : input, docs, language == null ? "" : language,
                caseId == null ? "" : caseId.toString()));
        UUID replay = replay(owner, "workflow", key, fingerprint);
        if (replay != null) {
            workflow(owner, replay);
            return replay;
        }
        checkDocuments(owner, docs);
        if (caseId != null) caseById(owner, caseId);
        long pending = db.sql("SELECT count(*) FROM workflow_requests WHERE owner_id=:owner AND status IN ('queued','running')")
                .param("owner", owner).query(Long.class).single();
        if (pending >= 8) throw problem(HttpStatus.TOO_MANY_REQUESTS, "workflow_queue_limit", "Wait for an existing workflow to finish before submitting another.");
        UUID id = UUID.randomUUID();
        db.sql("""
                INSERT INTO workflow_requests(id,owner_id,input,requested_language,document_ids,case_id)
                VALUES (:id,:owner,:input,:language,CAST(:docs AS uuid[]),:caseId)
                """).param("id", id).param("owner", owner).param("input", input).param("language", language)
                .param("docs", array(docs)).param("caseId", caseId).update();
        saveKey(owner, "workflow", key, fingerprint, id);
        return id;
    }

    Map<String, Object> workflow(UUID owner, UUID id) {
        return db.sql("SELECT * FROM workflow_requests WHERE owner_id=:owner AND id=:id")
                .param("owner", owner).param("id", id).query((rs, row) -> workflowRow(rs)).optional()
                .orElseThrow(WorkspaceValues::missing);
    }

    Map<String, Object> workflows(UUID owner, UUID caseId, String cursor, int limit) {
        if (caseId != null) caseById(owner, caseId);
        UUID after = decodeCursor(cursor, owner, "workflows:" + caseId);
        if (after != null) {
            var row = workflow(owner, after);
            if (caseId != null && !caseId.equals(row.get("caseId"))) throw invalid("The cursor belongs to a different list.");
        }
        var rows = db.sql("""
                SELECT * FROM workflow_requests w WHERE owner_id=:owner
                    AND (CAST(:caseId AS uuid) IS NULL OR case_id=:caseId)
                    AND (CAST(:after AS uuid) IS NULL OR (created_at,id) <
                         (SELECT created_at,id FROM workflow_requests WHERE id=:after AND owner_id=:owner))
                    ORDER BY created_at DESC,id DESC LIMIT :limit
                """).param("owner", owner).param("caseId", caseId).param("after", after).param("limit", limit + 1)
                .query((rs, row) -> workflowRow(rs)).list();
        return page(rows, limit, owner, "workflows:" + caseId);
    }

    Job claim() {
        return db.sql("""
                WITH next AS (
                    SELECT id FROM workflow_requests WHERE status='queued'
                        OR (status='running' AND lease_until < CURRENT_TIMESTAMP)
                    ORDER BY created_at,id FOR UPDATE SKIP LOCKED LIMIT 1
                )
                UPDATE workflow_requests w SET status='running',lease_id=:lease,
                    lease_until=CURRENT_TIMESTAMP + INTERVAL '60 seconds',updated_at=CURRENT_TIMESTAMP
                FROM next WHERE w.id=next.id RETURNING w.*
                """).param("lease", UUID.randomUUID()).query((rs, row) -> new Job(
                        rs.getObject("id", UUID.class), rs.getObject("owner_id", UUID.class), rs.getObject("lease_id", UUID.class),
                        rs.getString("input"), rs.getString("requested_language"), ids(rs), json.read(rs.getString("progress"))))
                .optional().orElse(null);
    }

    boolean checkpoint(Job job, Map<String, Object> progress) {
        return db.sql("""
                UPDATE workflow_requests SET progress=CAST(:progress AS jsonb),updated_at=CURRENT_TIMESTAMP,
                    lease_until=CURRENT_TIMESTAMP + INTERVAL '60 seconds'
                WHERE id=:id AND lease_id=:lease AND status='running'
                """).param("progress", json.write(progress)).param("id", job.id()).param("lease", job.lease()).update() == 1;
    }

    void complete(Job job, String status, Map<String, Object> result, Map<String, Object> progress) {
        db.sql("""
                UPDATE workflow_requests SET status=:status,result=CAST(:result AS jsonb),
                    progress=CAST(:progress AS jsonb),input=NULL,updated_at=CURRENT_TIMESTAMP,
                    finished_at=CURRENT_TIMESTAMP,lease_id=NULL,lease_until=NULL
                WHERE id=:id AND lease_id=:lease AND status='running'
                """).param("status", status).param("result", result == null ? null : json.write(result))
                .param("progress", json.write(Map.of("steps", progress.getOrDefault("steps", List.of()))))
                .param("id", job.id()).param("lease", job.lease()).update();
    }

    @Transactional
    Map<String, Object> createCase(UUID owner, String key, String title, List<UUID> docs, UUID requestId) {
        lockOwner(owner);
        String fingerprint = fingerprint(List.of(title, docs == null ? "" : docs, requestId == null ? "" : requestId.toString()));
        UUID replay = replay(owner, "case", key, fingerprint);
        if (replay != null) return caseById(owner, replay);
        List<Map<String, Object>> actions = List.of();
        if (requestId != null) {
            var source = workflow(owner, requestId);
            if (source.containsKey("caseId")) throw conflict("This workflow already belongs to a case.");
            if (!source.containsKey("result")) throw problem(HttpStatus.UNPROCESSABLE_CONTENT, "workflow_incomplete",
                    "Choose a successful or partial workflow.");
            if (docs == null) docs = documentIds(owner, requestId);
            actions = initialActions(object(source.get("result")));
        }
        if (docs == null) docs = List.of();
        checkDocuments(owner, docs);
        UUID id = UUID.randomUUID();
        db.sql("""
                INSERT INTO saved_cases(id,owner_id,title,document_ids,actions,source_request_id)
                VALUES(:id,:owner,:title,CAST(:docs AS uuid[]),CAST(:actions AS jsonb),:requestId)
                """).param("id", id).param("owner", owner).param("title", title).param("docs", array(docs))
                .param("actions", json.write(Map.of("items", actions))).param("requestId", requestId).update();
        if (requestId != null) {
            db.sql("UPDATE workflow_requests SET case_id=:case WHERE id=:id AND owner_id=:owner")
                    .param("case", id).param("id", requestId).param("owner", owner).update();
        }
        saveKey(owner, "case", key, fingerprint, id);
        return caseById(owner, id);
    }

    @Transactional
    Map<String, Object> updateCase(UUID owner, UUID id, int revision, String title, String status,
            List<UUID> docs, UUID actionId, Boolean completed) {
        lockOwner(owner);
        var current = caseById(owner, id);
        if (!Integer.valueOf(revision).equals(current.get("revision"))) throw conflict("Reload the case before updating it.");
        if (docs != null) checkDocuments(owner, docs);
        var actions = objects(current.get("actions"));
        if (actionId != null) {
            var action = actions.stream().filter(item -> actionId.toString().equals(String.valueOf(item.get("id"))))
                    .findFirst().orElseThrow(WorkspaceValues::missing);
            action.put("completed", completed);
            if (Boolean.TRUE.equals(completed)) action.put("completedAt", Instant.now().toString());
            else action.remove("completedAt");
        }
        db.sql("""
                UPDATE saved_cases SET title=COALESCE(:title,title),status=COALESCE(:status,status),
                    document_ids=COALESCE(CAST(:docs AS uuid[]),document_ids),actions=CAST(:actions AS jsonb),
                    revision=revision+1,updated_at=CURRENT_TIMESTAMP WHERE owner_id=:owner AND id=:id
                """).param("title", title).param("status", status).param("docs", docs == null ? null : array(docs))
                .param("actions", json.write(Map.of("items", actions))).param("owner", owner).param("id", id).update();
        return caseById(owner, id);
    }

    Map<String, Object> caseById(UUID owner, UUID id) {
        return db.sql("SELECT * FROM saved_cases WHERE owner_id=:owner AND id=:id").param("owner", owner).param("id", id)
                .query((rs, row) -> caseRow(rs)).optional().orElseThrow(WorkspaceValues::missing);
    }

    Map<String, Object> cases(UUID owner, String cursor, int limit) {
        UUID after = decodeCursor(cursor, owner, "cases");
        if (after != null) caseById(owner, after);
        var rows = db.sql("""
                SELECT * FROM saved_cases WHERE owner_id=:owner AND (CAST(:after AS uuid) IS NULL OR
                    (updated_at,id) < (SELECT updated_at,id FROM saved_cases WHERE owner_id=:owner AND id=:after))
                    ORDER BY updated_at DESC,id DESC LIMIT :limit
                """).param("owner", owner).param("after", after).param("limit", limit + 1)
                .query((rs, row) -> caseRow(rs)).list();
        return page(rows, limit, owner, "cases");
    }

    @Transactional
    void deleteCase(UUID owner, UUID id) {
        lockOwner(owner);
        if (db.sql("DELETE FROM saved_cases WHERE owner_id=:owner AND id=:id")
                .param("owner", owner).param("id", id).update() != 1) throw missing();
    }

    private List<UUID> documentIds(UUID owner, UUID id) {
        return db.sql("SELECT document_ids FROM workflow_requests WHERE owner_id=:owner AND id=:id")
                .param("owner", owner).param("id", id).query((rs, row) -> ids(rs)).single();
    }

    private void checkDocuments(UUID owner, List<UUID> docs) {
        if (docs.isEmpty()) return;
        long count = db.sql("SELECT count(*) FROM evidence_documents WHERE owner_id=:owner AND id=ANY(CAST(:ids AS uuid[]))")
                .param("owner", owner).param("ids", array(docs)).query(Long.class).single();
        if (count != docs.size()) throw missing();
    }

    private void lockOwner(UUID owner) {
        db.sql("SELECT id FROM accounts WHERE id=:owner FOR UPDATE").param("owner", owner)
                .query(UUID.class).optional().orElseThrow(WorkspaceValues::missing);
    }

    private UUID replay(UUID owner, String operation, String key, String fingerprint) {
        db.sql("DELETE FROM request_keys WHERE owner_id=:owner AND expires_at<=CURRENT_TIMESTAMP").param("owner", owner).update();
        return db.sql("SELECT fingerprint,resource_id FROM request_keys WHERE owner_id=:owner AND operation=:operation AND key=:key")
                .param("owner", owner).param("operation", operation).param("key", key)
                .query((rs, row) -> {
                    if (!fingerprint.equals(rs.getString("fingerprint"))) throw conflict("This key was used for a different request.");
                    return rs.getObject("resource_id", UUID.class);
                }).optional().orElse(null);
    }

    private void saveKey(UUID owner, String operation, String key, String fingerprint, UUID id) {
        db.sql("INSERT INTO request_keys(owner_id,operation,key,fingerprint,resource_id) VALUES(:owner,:operation,:key,:fingerprint,:id)")
                .param("owner", owner).param("operation", operation).param("key", key)
                .param("fingerprint", fingerprint).param("id", id).update();
    }

    private String fingerprint(Object value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.write(value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private Map<String, Object> workflowRow(ResultSet rs) throws SQLException {
        var response = new LinkedHashMap<String, Object>();
        response.put("id", rs.getObject("id", UUID.class));
        response.put("status", rs.getString("status"));
        response.put("createdAt", instant(rs, "created_at"));
        response.put("updatedAt", instant(rs, "updated_at"));
        response.put("steps", objects(json.read(rs.getString("progress")).get("steps")));
        response.put("documentIds", ids(rs));
        if (rs.getObject("case_id") != null) response.put("caseId", rs.getObject("case_id", UUID.class));
        if (rs.getObject("finished_at") != null) response.put("finishedAt", instant(rs, "finished_at"));
        if (rs.getString("result") != null) response.put("result", json.read(rs.getString("result")));
        return response;
    }

    private Map<String, Object> caseRow(ResultSet rs) throws SQLException {
        return Map.of("id", rs.getObject("id", UUID.class), "title", rs.getString("title"), "status", rs.getString("status"),
                "revision", rs.getInt("revision"), "documentIds", ids(rs), "updatedAt", instant(rs, "updated_at"),
                "actions", objects(json.read(rs.getString("actions")).get("items")));
    }

    private static List<Map<String, Object>> initialActions(Map<String, Object> result) {
        var actions = new ArrayList<Map<String, Object>>();
        for (var step : objects(object(result.get("resolution")).get("steps"))) {
            actions.add(Map.of("id", step.get("id"), "title", step.get("title"), "completed", false));
        }
        for (var document : objects(result.get("documents"))) {
            if (!(document.get("checklist") instanceof List<?> checklist)) continue;
            for (Object entry : checklist) {
                if (actions.size() < 24 && actions.stream().noneMatch(action -> entry.equals(action.get("title")))) {
                    actions.add(Map.of("id", UUID.nameUUIDFromBytes(entry.toString().getBytes(StandardCharsets.UTF_8)),
                            "title", entry, "completed", false));
                }
            }
        }
        return actions;
    }

    private static String array(List<UUID> ids) {
        return ids.toString().replace("[", "{").replace("]", "}").replace(" ", "");
    }

    private static List<UUID> ids(ResultSet rs) throws SQLException {
        var array = rs.getArray("document_ids");
        try { return List.of((UUID[]) array.getArray()); }
        finally { array.free(); }
    }

    private static Instant instant(ResultSet rs, String key) throws SQLException {
        return rs.getObject(key, OffsetDateTime.class).toInstant();
    }

    private static Map<String, Object> page(List<Map<String, Object>> rows, int limit, UUID owner, String scope) {
        if (rows.size() <= limit) return Map.of("items", rows);
        var slice = rows.subList(0, limit);
        String value = owner + "|" + scope + "|" + slice.get(limit - 1).get("id");
        return Map.of("items", slice, "nextCursor", Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static UUID decodeCursor(String cursor, UUID owner, String scope) {
        if (cursor == null) return null;
        if (cursor.length() > 512) throw invalid("Invalid cursor.");
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String prefix = owner + "|" + scope + "|";
            if (decoded.startsWith(prefix)) return UUID.fromString(decoded.substring(prefix.length()));
        } catch (IllegalArgumentException ignored) {
            // A cursor is accepted only for the owner and list that issued it.
        }
        throw invalid("Invalid cursor.");
    }

    record FileData(String mediaType, byte[] contents) {}
    record Job(UUID id, UUID owner, UUID lease, String input, String language, List<UUID> documentIds, Map<String, Object> progress) {}
}
