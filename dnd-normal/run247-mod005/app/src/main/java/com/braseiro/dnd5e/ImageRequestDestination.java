package com.braseiro.dnd5e;

import android.content.SharedPreferences;
import java.util.UUID;

/** One explicit image destination per request, persisted across Activity recreation. */
final class ImageRequestDestination {
    static final String SCENE="pending_scene_image_fingerprint_v2";
    static final String REQUEST="pending_image_request_id";
    static final String TYPE="pending_image_target_type";
    static final String ID="pending_image_target_id";
    private ImageRequestDestination(){}
    static SharedPreferences.Editor clearPortrait(SharedPreferences.Editor e){
        return e.remove("pending_image_target_world").remove("pending_portrait_saved_uri")
            .remove(TYPE).remove(ID).remove("pending_image_target_stable_id")
            .remove("pending_image_target_name").remove("pending_npc_portrait_id")
            .remove("pending_npc_portrait_stable_id").remove("pending_npc_portrait_name");
    }
    static boolean beginScene(SharedPreferences p,String fingerprint){
        if(p==null||fingerprint==null||fingerprint.isEmpty())return false;
        return clearPortrait(p.edit()).putString(SCENE,fingerprint)
            .putString(REQUEST,UUID.randomUUID().toString()).commit();
    }
    static boolean beginPortrait(SharedPreferences p,String type,long id,String stable,String name,String world){
        if(p==null||id<=0||!portraitType(type))return false;
        SharedPreferences.Editor e=clearPortrait(p.edit()).remove(SCENE)
            .putString(REQUEST,UUID.randomUUID().toString()).putString(TYPE,type).putLong(ID,id)
            .putString("pending_image_target_stable_id",stable==null?"":stable)
            .putString("pending_image_target_name",name==null?"":name)
            .putString("pending_image_target_world",world==null?"":world);
        if("NPC".equals(type))e.putLong("pending_npc_portrait_id",id)
            .putString("pending_npc_portrait_stable_id",stable==null?"":stable)
            .putString("pending_npc_portrait_name",name==null?"":name);
        return e.commit();
    }
    private static boolean portraitType(String type){
        return "HERO".equals(type)||"NPC".equals(type)||"COMBATANT".equals(type)||"MONSTER".equals(type);
    }
    static boolean isPortrait(SharedPreferences p){
        if(p==null||!p.getString(SCENE,"").isEmpty())return false;
        return (p.getLong(ID,0)>0&&portraitType(p.getString(TYPE,"")))||p.getLong("pending_npc_portrait_id",0)>0;
    }
    /** Bind the copied image to the request that was active at share receipt. */
    static String snapshot(SharedPreferences p){
        String scene=p.getString(SCENE,"");
        String request=p.getString(REQUEST,"");
        if(!request.isEmpty()&&(!scene.isEmpty()||isPortrait(p)))return request;
        if(!scene.isEmpty())return "legacy-scene:"+scene;
        if(isPortrait(p))return "legacy-portrait:"+p.getString(TYPE,"NPC")+":"+p.getLong(ID,p.getLong("pending_npc_portrait_id",0));
        return "unsolicited";
    }
    static boolean matches(SharedPreferences p,String snapshot){
        return snapshot!=null&&snapshot.equals(snapshot(p));
    }
    static void clearPortraitIfCurrent(SharedPreferences p,String expected){
        if(matches(p,expected)&&isPortrait(p))clearPortrait(p.edit()).remove(REQUEST).commit();
    }
    static void clearSceneIfCurrent(SharedPreferences p,String expected){
        if(matches(p,expected)&&!p.getString(SCENE,"").isEmpty())
            clearPortrait(p.edit()).remove(SCENE).remove(REQUEST).commit();
    }
}
