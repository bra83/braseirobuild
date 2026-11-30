package com.braseiro.dnd5e;

import org.json.JSONObject;
import java.util.regex.Pattern;

/**
 * Host interpretation of the persisted structured location, not the narration.
 * The current save stores a location label and hex. Unknown detail stays unknown;
 * do not invent a building, room number, or a connection in an old save.
 * Indoor transitions in a known room/corridor use a small explicit topology.
 */
final class DndPhysicalPosition {
    enum Point { UNKNOWN, ESTABLISHMENT, HALL, CORRIDOR, ROOM_THRESHOLD, ROOM }
    private DndPhysicalPosition(){}
    static final class Position {
        final String hex,location;
        final Point point;
        Position(String h,String l,Point p){hex=h;location=l;point=p;}
        JSONObject evidence()throws Exception{
            return new JSONObject().put("hex_id",hex).put("confirmed_location",location)
                .put("point",point.name()).put("room",point==Point.ROOM?"quarto":"")
                .put("reachable_target",point==Point.ROOM_THRESHOLD?"porta do quarto":"");
        }
    }
    static Position read(JSONObject scene){
        String hex=scene==null?"":scene.optString("hex_id","").trim();
        String location=scene==null?"":scene.optString("location","").trim();
        return new Position(hex,location,point(location));
    }
    static Point point(String label){
        String s=FictionTurnIntent.fold(label==null?"":label);
        if(s.matches(".*\\b(?:diante|frente|defronte|junto)\\b.*\\bporta do quarto\\b.*"))return Point.ROOM_THRESHOLD;
        if(s.matches(".*\\bcorredor\\b.*"))return Point.CORRIDOR;
        if(s.matches(".*\\bsalao\\b.*"))return Point.HALL;
        if(s.matches("^(?:(?:dentro do|no|meu) )?quarto(?: [0-9]+)?$"))return Point.ROOM;
        if(s.matches(".*\\b(?:pousada|estalagem|taverna)\\b.*"))return Point.ESTABLISHMENT;
        return Point.UNKNOWN;
    }
    private static boolean matches(String a,String regex){return Pattern.compile(regex).matcher(a).find();}
    static boolean explicitThreshold(String action){
        String a=FictionTurnIntent.fold(SceneActionClock.cleanPlayerAction(action));
        return matches(a,"\\b(?:subo|subir|subimos|vou|vamos|sigo|caminho|aproximo|paro|parar)\\b")
            &&matches(a,"\\b(?:diante|frente|defronte|junto)\\b.*\\bporta do quarto\\b")
            &&!matches(a,"\\b(?:nao|antes de|se eu|pretendo)\\b");
    }
    static boolean explicitRoomEntry(String action){
        String a=FictionTurnIntent.fold(SceneActionClock.cleanPlayerAction(action));
        return matches(a,"\\b(?:entro|entramos|entrar)\\b.*\\bquarto\\b")
            &&!matches(a,"\\b(?:nao|antes de|se eu|pretendo)\\b");
    }
    static boolean opensDoorOnly(String action){
        String a=FictionTurnIntent.fold(SceneActionClock.cleanPlayerAction(action));
        return matches(a,"\\b(?:abro|abrimos|abrir|abra)\\b.*\\bporta\\b")
            &&!matches(a,"\\b(?:entro|entramos|entrar|atravesso|atravessar)\\b");
    }
    /** Do not convert a declared destination into a completed displacement.
     * A matching structured proposal remains required for reaching a threshold
     * or entering a room. Opening a door alone is not crossing it. */
    static String acceptedLocalLocation(Position before,String proposed,String action){
        if(before==null||before.location.isEmpty()||proposed==null||proposed.trim().isEmpty())return proposed;
        Point next=point(proposed);
        // Continuing a local search is not authorization to relocate the actor.
        if(SceneSessionContinuity.continuedGathering(before.location,action))return before.location;
        if(before.point==Point.ROOM_THRESHOLD&&opensDoorOnly(action))return before.location;
        if(explicitThreshold(action)){
            return next==Point.ROOM_THRESHOLD?proposed:before.location;
        }
        if(before.point==Point.ROOM_THRESHOLD&&next==Point.ROOM&&!explicitRoomEntry(action))return before.location;
        return proposed;
    }
    static void bindInterruption(JSONObject check,JSONObject scene,String action)throws Exception{
        if(check==null||check.length()==0)return;
        Position before=read(scene);
        check.put("position_at_interrupt",before.evidence());
        // Destination is an intention, never a mutation of current position.
        if(explicitThreshold(action))check.put("intended_destination","porta do quarto");
        else if(explicitRoomEntry(action))check.put("intended_destination","quarto");
        else {
            String declared=FictionTurnIntent.fold(SceneActionClock.cleanPlayerAction(action));
            if(matches(declared,"\\b(?:subo|subir|subimos|vou|vamos|ir)\\b.*\\b(?:pro|para o|para meu|ao|ate o|no|meu)\\b.*\\bquarto\\b"))
                check.put("intended_destination","quarto");
        }
    }

    /** Older saves without position evidence are not silently rejected. */
    static boolean stillAtInterruption(JSONObject check,JSONObject current){
        JSONObject origin=check==null?null:check.optJSONObject("position_at_interrupt");
        if(origin==null)return true;
        Position now=read(current);
        String hex=origin.optString("hex_id",""),loc=origin.optString("confirmed_location","");
        return (hex.isEmpty()||hex.equalsIgnoreCase(now.hex))
            &&(loc.isEmpty()||FictionTurnIntent.fold(loc).equals(FictionTurnIntent.fold(now.location)));
    }
}
