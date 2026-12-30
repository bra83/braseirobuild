package com.braseiro.dnd5e;

import android.app.*;
import android.content.Context;
import android.os.*;
import android.util.Log;
import android.database.DatabaseUtils;
import java.util.*;
import org.json.*;

public final class DeviceSoak extends Instrumentation {
    private String phase;
    private static final String NAME="soak6726.db";
    private static final String TEXT="Auri, você identifica hortelã.\n\nSimmon, você ouve passos na varanda.\n\nWilem, você conclui que a chuva durará duas horas.\n\nKvothe, Kote confirma a rota.";
    private static void check(boolean ok,String detail){if(!ok)throw new AssertionError(detail);}
    @Override public void onCreate(Bundle args){super.onCreate(args);phase=args.getString("phase");start();}
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            Context ctx=getTargetContext();
            if("seed".equals(phase))ctx.deleteDatabase(NAME);
            AppDb db=new AppDb(ctx,NAME);
            try{execute(db,out);}finally{db.close();}
            out.putString("braseiro","OK_"+phase);
            finish(Activity.RESULT_OK,out);
        }catch(Throwable e){out.putString("failure",Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,out);}
    }
    private long stage(AppDb db,String action,String story)throws Exception{
        JSONObject env=new JSONObject().put("_master_validation",new JSONObject().put("valid",true))
            .put("scene_state",new JSONObject().put("location","Pousada"));
        long id=SceneReviewResume.stage(db,new StateTransactionManager(db),env,story,action,
            new JSONArray().put("Perguntar a Kote"),new JSONArray(),"",new JSONObject(),new JSONObject());
        check(id>0,"stage failed");return id;
    }
    private void settle(AppDb db,long id,SceneReviewResume r,boolean inject)throws Exception{
        String key=r.envelope.getString("_scene_commit_id");
        db.runInTransactionChecked(()->{
            db.markSceneCommitCommittingChecked(key);
            db.saveStoryState(true,r.narration,"",r.ui.getJSONArray("options").toString(),"",r.action);
            db.addJournalChecked("soak6726",r.narration,"scene");
            if(inject)throw new IllegalArgumentException("injected");
            new StateTransactionManager(db).applied(id);
            db.markSceneCommitCommittedChecked(key);
        });
    }
    private long records(AppDb db){
        return DatabaseUtils.longForQuery(db.getReadableDatabase(),"SELECT count(*) FROM journal WHERE title='soak6726'",null);
    }
    private void execute(AppDb db,Bundle out)throws Exception{
        Runtime rt=Runtime.getRuntime();
        out.putLong("heap_limit",rt.maxMemory());
        check(rt.maxMemory()<=256L*1024*1024,"heap limit "+rt.maxMemory());
        db.getStoryState();
        LinkedHashMap<String,String> actions=new LinkedHashMap<>();
        actions.put("Auri","Separar as folhas.");actions.put("Simmon","Ficar na varanda.");
        actions.put("Wilem","Olhar o céu.");actions.put("Kvothe","Perguntar a Kote pela rota.");
        String batch=PartyTurnBatch.build(actions);
        if("seed".equals(phase)){
            db.saveStoryState(true,"Anterior","","[]","","");
            StringBuilder filler=new StringBuilder();
            for(int i=0;i<16;i++)filler.append(TEXT);
            db.runInTransactionChecked(()->{for(int i=0;i<1000;i++)db.addJournalChecked("Histórico "+i,filler.toString(),"scene");});
            stage(db,batch,TEXT);return;
        }
        db.sceneCommitRecoveryState();
        if("verify".equals(phase)){
            check(records(db)==301&&SceneReviewResume.latest(db)<0,"after restart");
            check(db.getReadableDatabase().isDatabaseIntegrityOk(),"SQLite integrity");return;
        }
        long id=SceneReviewResume.latest(db);
        check(id>0,"missing pending");
        SceneReviewResume saved=new SceneReviewResume(db,id);
        check(TEXT.equals(saved.narration)&&batch.equals(saved.action)&&saved.ui.getJSONArray("options").length()==1,"lost proposal");
        try{settle(db,id,saved,true);throw new AssertionError("rollback");}catch(IllegalArgumentException ex){check("injected".equals(ex.getMessage()),"unexpected failure");}
        check(records(db)==0&&"Anterior".equals(db.getStoryState().getString("last_narration")),"partial write");
        settle(db,id,new SceneReviewResume(db,id),false);
        try{settle(db,id,saved,false);throw new AssertionError("duplicate");}catch(IllegalStateException expected){}
        check(records(db)==1&&SceneReviewResume.latest(db)<0,"double write");
        long stale=stage(db,batch,TEXT);
        db.saveStoryState(true,"Alterada","","[]","","");
        try{new SceneReviewResume(db,stale);throw new AssertionError("stale accepted");}catch(IllegalStateException expected){}
        new StateTransactionManager(db).discarded(stale);
        long start=SystemClock.elapsedRealtime(),peak=0,pss=0;
        for(int i=1;i<=300;i++){
            String story=TEXT+" Turno "+i+".";
            String input=PartyTurnBatch.build(actions);
            check(PartyTurnBatch.parse(input).size()==4,"party size");
            String reason=PartyResolution.blocker(input,new JSONObject().put("narration",story),new JSONObject(),new ArrayList<>());
            check(reason.isEmpty(),reason);
            long tx=stage(db,input,story);
            settle(db,tx,new SceneReviewResume(db,tx),false);
            if(i%25==0){
                db.close();
                check(story.equals(db.getStoryState().getString("last_narration")),"lost turn "+i);
                check(records(db)==i+1,"count "+i);
                pss=Math.max(pss,Debug.getPss());
            }
            peak=Math.max(peak,rt.totalMemory()-rt.freeMemory());
            SystemClock.sleep(1000);
        }
        out.putLong("elapsed_ms",SystemClock.elapsedRealtime()-start);
        out.putLong("sampled_peak_java_bytes",peak);out.putLong("sampled_peak_pss_kib",pss);
        out.putLong("records",records(db));
    }
}