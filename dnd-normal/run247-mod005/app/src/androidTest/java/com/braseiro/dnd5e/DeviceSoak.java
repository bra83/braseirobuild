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
            if(phase.startsWith("ui")){
                uiCheck(ctx);
                out.putString("braseiro","OK_"+phase);finish(Activity.RESULT_OK,out);return;
            }
            if("seed".equals(phase))ctx.deleteDatabase(NAME);
            AppDb db=new AppDb(ctx,NAME);
            try{execute(db,out);}finally{db.close();}
            out.putString("braseiro","OK_"+phase);
            finish(Activity.RESULT_OK,out);
        }catch(Throwable e){out.putString("failure",Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,out);}
    }
    private void uiCheck(Context ctx)throws Exception{
        android.content.Intent intent=new android.content.Intent(ctx,MainActivity.class);
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity=(MainActivity)startActivitySync(intent);
        for(int i=0;i<100 && activity.db==null;i++)SystemClock.sleep(200);
        SystemClock.sleep(3500);
        waitForIdleSync();
        AppDb db=activity.db;
        check(db!=null,"startup");
        if(phase.equals("uiSeed")||phase.equals("uiReseed")){
            long pending=stage(db,"Pergunto pela estrada.",TEXT);
            if(phase.equals("uiReseed")){
                // Reproduce the 6.7.28 rollback marker and missing effect key.
                db.setPendingTransactionRollbackSnapshot(pending,"legacy.json");
                db.getWritableDatabase().execSQL("UPDATE pending_transactions SET status='failed',effect_key='' WHERE id=?",new Object[]{pending});
                java.lang.reflect.Field field=MainActivity.class.getDeclaredField("prefs");field.setAccessible(true);
                ((android.content.SharedPreferences)field.get(activity)).edit().putBoolean("db_integrity_blocked",true).commit();
                db.runInTransactionChecked(()->{
                    for(int i=0;i<768;i++)db.getWritableDatabase().execSQL("INSERT INTO audit_log(world_profile,category,title,summary,created_at) VALUES(?, 'stress','audit',hex(zeroblob(16384)),?)",new Object[]{db.getActiveMapProfile(),i});
                });
            }
            return;
        }
        if(!phase.equals("uiVerify")){
            long id=SceneReviewResume.latest(db);
            check(id>0,"UI pending missing");
            SceneReviewResume proposal=new SceneReviewResume(db,id);
            java.lang.reflect.Method open=MainActivity.class.getDeclaredMethod("resumeSavedReview",long.class);
            open.setAccessible(true);
            Throwable[] error={null};
            runOnMainSync(()->{try{open.invoke(activity,id);}catch(Throwable ex){error[0]=ex;}});
            if(error[0]!=null)throw new AssertionError(error[0]);
            String label=phase.equals("uiDiscard")?"DESCARTAR CENA":"APLICAR TUDO";
            boolean clicked=false;
            for(int i=0;i<30&&!clicked;i++){
                SystemClock.sleep(300);
                android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
                if(root!=null)for(android.view.accessibility.AccessibilityNodeInfo item:root.findAccessibilityNodeInfosByText(label)){
                    if(label.equalsIgnoreCase(String.valueOf(item.getText()))&&item.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)){clicked=true;break;}
                }
            }
            check(clicked,"missing dialog button "+label);
            for(int i=0;i<400 && db.getPendingTransaction(id).optString("status").matches("pending|failed");i++)SystemClock.sleep(300);
            waitForIdleSync();
            String status=db.getPendingTransaction(id).optString("status");
            check((phase.equals("uiDiscard")?"discarded":"applied").equals(status),"review status "+status);
            if(phase.equals("uiDiscard")){
                check(!TEXT.equals(db.getStoryState().optString("last_narration")),"discard applied");return;
            }
            check(db.isSceneCommitCommitted(proposal.envelope.getString("_scene_commit_id")),"no receipt");
        }
        if(phase.equals("uiVerify")){
            db.getWritableDatabase().execSQL("DELETE FROM effect_receipts WHERE effect_key IN (SELECT 'scene:'||commit_id FROM scene_commit_journal WHERE status='COMMITTED')");
            db.getWritableDatabase().execSQL("UPDATE pending_transactions SET effect_key='' WHERE status='applied' AND title='Consequências da cena'");
            check(!db.healthCheck().optBoolean("healthy"),"missing proof ignored");
            db.repairSceneKeys();
        }
        JSONObject health=db.healthCheck();
        check(health.optBoolean("healthy"),"integrity "+health);
        check(TEXT.equals(db.getStoryState().optString("last_narration")),"missing canonical story");
        check(DatabaseUtils.longForQuery(db.getReadableDatabase(),"SELECT count(*) FROM journal WHERE body LIKE '%Pergunto pela estrada%'",null)==1,"journal count");
    }
    private long stage(AppDb db,String action,String story)throws Exception{
        JSONObject env=new JSONObject().put("_master_validation",new JSONObject().put("valid",true))
            .put("scene_state",new JSONObject().put("location","Pousada"));
        long id=SceneReviewResume.stage(db,new StateTransactionManager(db),env,story,action,
            new JSONArray().put("Perguntar a Kote"),new JSONArray(),"",new JSONObject(),new JSONObject(),
                MasterOrchestrator.Plan.forTest(action,"","continuation","PLAYER_ACTION"));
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
        check(saved.plan()!=null&&batch.equals(saved.plan().declaredAction)&&TEXT.equals(saved.narration)&&batch.equals(saved.action)&&saved.ui.getJSONArray("options").length()==1,"lost proposal");
        try{settle(db,id,saved,true);throw new AssertionError("rollback");}catch(IllegalArgumentException ex){check("injected".equals(ex.getMessage()),"unexpected failure");}
        check(records(db)==0&&"Anterior".equals(db.getStoryState().getString("last_narration")),"partial write");
        settle(db,id,new SceneReviewResume(db,id),false);
        try{settle(db,id,saved,false);throw new AssertionError("duplicate");}catch(IllegalStateException expected){}
        check(records(db)==1&&SceneReviewResume.latest(db)<0,"double write");
        long stale=stage(db,batch,TEXT);
        db.saveStoryState(true,"Alterada","","[]","","");
        try{new SceneReviewResume(db,stale);throw new AssertionError("stale accepted");}catch(IllegalStateException expected){}
        new StateTransactionManager(db).discarded(stale);
        Context ctx=getTargetContext();
        java.io.File file=new java.io.File(ctx.getCacheDir(),"terrain.png");
        android.graphics.Bitmap terrain=android.graphics.Bitmap.createBitmap(4096,4096,android.graphics.Bitmap.Config.ARGB_8888);
        terrain.eraseColor(0xff647c54);
        try(java.io.FileOutputStream stream=new java.io.FileOutputStream(file)){
            check(terrain.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream),"terrain");
        }
        terrain.recycle();
        MapBoardView[] board=new MapBoardView[1];
        boolean[] loaded={false};
        runOnMainSync(()->{
            board[0]=new MapBoardView(ctx);board[0].layout(0,0,1080,1080);
            loaded[0]=board[0].load(android.net.Uri.fromFile(file));
        });
        check(loaded[0],"load map");
        android.graphics.Bitmap frame=android.graphics.Bitmap.createBitmap(1080,1080,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas=new android.graphics.Canvas(frame);
        CampaignSafetyManager safety=new CampaignSafetyManager(ctx,db);
        long start=SystemClock.elapsedRealtime(),peak=0,pss=0;
        for(int i=1;i<=300;i++){
            String story=TEXT+" Turno "+i+".";
            String input=PartyTurnBatch.build(actions);
            check(PartyTurnBatch.parse(input).size()==4,"party size");
            String reason=PartyResolution.blocker(input,new JSONObject().put("narration",story),new JSONObject(),new ArrayList<>());
            check(reason.isEmpty(),reason);
            long tx=stage(db,input,story);
            settle(db,tx,new SceneReviewResume(db,tx),false);
            if(i%5==0){
                int step=i;
                runOnMainSync(()->{
                    board[0].focusMapPoint(1000+step*4,1500+step,2f);
                    board[0].draw(canvas);
                });
            }
            if(i%50==0)check(safety.beforeDestructiveChange("soak").length()>0,"empty snapshot");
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