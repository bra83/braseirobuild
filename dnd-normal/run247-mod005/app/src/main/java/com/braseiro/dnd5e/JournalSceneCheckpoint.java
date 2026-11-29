package com.braseiro.dnd5e;
import org.json.*;
import java.util.List;

/** Exact binding of a portable checkpoint to a committed journal row. */
final class JournalSceneCheckpoint {
    private JournalSceneCheckpoint(){}
    static String identity(JSONObject row){
        if(row==null)return "";
        return IntegrityHash.sha256(row.optLong("id")+"|"+row.optLong("created_at")+"|"+row.optString("body"));
    }
    static boolean sceneMatches(JSONObject story,JSONObject row){
        if(story==null||row==null||!"Cena".equalsIgnoreCase(row.optString("kind"))||row.optLong("id")<=0||!row.optString("adventure_archive_key","").isEmpty())return false;
        String body=row.optString("body",""), marker="NARRAÇÃO DO MESTRE:\n";
        int at=body.indexOf(marker);
        String narration=story.optString("last_narration","").trim();
        return at>=0&&!narration.isEmpty()&&narration.equals(body.substring(at+marker.length()).trim());
    }
    static JSONObject currentEntry(JSONObject story,List<JSONObject> rows){
        if(rows!=null)for(JSONObject row:rows)if(sceneMatches(story,row))return row;
        return new JSONObject();
    }
    static boolean matches(JSONObject backup,JSONObject row){
        if(backup==null||!sceneMatches(backup.optJSONObject("storyState"),row))return false;
        JSONArray journal=backup.optJSONArray("journal");
        if(journal!=null)for(int i=0;i<journal.length();i++){
            JSONObject item=journal.optJSONObject(i);
            if(item!=null&&identity(item).equals(identity(row)))return true;
        }
        return false;
    }
}
