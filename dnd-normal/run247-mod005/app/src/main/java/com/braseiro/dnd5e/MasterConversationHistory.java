package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Rehydrate the live Gemini conversation solely from committed, current adventure journal rows.
 * The latest host state remains authoritative; history supplies dialogue and causal context, not mutations.
 * Never persist or retransmit an unaccepted model response, private help chat, or archived adventure. */
final class MasterConversationHistory {
    private static final String ACTION = "AÇÃO DECLARADA:\n";
    private static final String ROLL = "ROLAGEM / RESOLUÇÃO MECÂNICA:\n";
    private static final String MASTER = "NARRAÇÃO DO MESTRE:\n";
    private MasterConversationHistory() {}

    static JSONArray fromJournal(List<JSONObject> journal, int maxTurns, int maxChars) {
        JSONArray result = new JSONArray();
        if (journal == null || maxTurns <= 0 || maxChars <= 0) return result;
        List<JSONObject> sorted = new ArrayList<>();
        for (JSONObject row : journal) {
            if (row != null && "Cena".equalsIgnoreCase(row.optString("kind"))
                    && row.optString("adventure_archive_key", "").trim().isEmpty()
                    && row.optLong("id", 0) > 0) sorted.add(row);
        }
        sorted.sort(Comparator.comparingLong((JSONObject row) -> row.optLong("id")).reversed());
        List<JSONObject[]> pairs = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        int chars = 0;
        for (JSONObject row : sorted) {
            if (pairs.size() >= maxTurns) break;
            if (!seen.add(row.optLong("id"))) continue;
            String body = row.optString("body", "").replace("\r\n", "\n");
            // The journal writer uses these exact section headers. Ignore unrelated prose.
            if (!(body.startsWith(ACTION) || body.startsWith(ROLL) || body.startsWith(MASTER))) continue;
            int marker = body.startsWith(MASTER) ? 0 : body.indexOf("\n\n" + MASTER);
            if (marker < 0) continue;
            int start = marker == 0 ? 0 : marker + 2;
            String narration = body.substring(start + MASTER.length()).trim();
            String declaration = body.substring(0, marker).trim();
            if (narration.isEmpty()) continue;
            if (declaration.isEmpty()) declaration = "Abertura da cena já registrada no diário.";
            try {
                JSONObject user = message("user", "TURNO ANTERIOR CONFIRMADO (diário " +
                        row.optLong("id") + "):\n" + declaration);
                JSONObject model = message("model", new JSONObject().put("narration", narration).toString());
                int cost = user.toString().length() + model.toString().length();
                // Keep a contiguous suffix of complete turns, not arbitrary sentence fragments.
                if (chars + cost > maxChars) break;
                chars += cost;
                pairs.add(new JSONObject[]{user, model});
            } catch (Exception invalid) {
                throw new IllegalStateException("Falha ao preparar histórico confirmado.", invalid);
            }
        }
        for (int i = pairs.size() - 1; i >= 0; i--) {
            result.put(pairs.get(i)[0]);
            result.put(pairs.get(i)[1]);
        }
        return result;
    }

    static JSONObject message(String role, String text) throws Exception {
        return new JSONObject().put("role", role)
                .put("parts", new JSONArray().put(new JSONObject().put("text", text)));
    }

    static JSONArray appendCurrent(JSONArray history, JSONObject current) {
        JSONArray out = new JSONArray();
        if (history != null) {
            // Accept only complete alternating pairs of text messages. Invalid history cannot poison the request.
            for (int i = 0; i + 1 < history.length(); i += 2) {
                JSONObject u = history.optJSONObject(i), m = history.optJSONObject(i + 1);
                if (!isTextMessage(u, "user") || !isTextMessage(m, "model")) continue;
                out.put(u).put(m);
            }
        }
        return out.put(current);
    }

    private static boolean isTextMessage(JSONObject row, String role) {
        if (row == null || !role.equals(row.optString("role"))) return false;
        JSONArray parts = row.optJSONArray("parts");
        JSONObject part = parts == null ? null : parts.optJSONObject(0);
        return parts != null && parts.length() == 1 && part != null && !part.optString("text").trim().isEmpty();
    }
}
