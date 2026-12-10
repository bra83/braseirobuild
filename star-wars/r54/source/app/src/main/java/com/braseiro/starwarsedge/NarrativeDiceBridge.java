package com.braseiro.starwarsedge;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** D&D native rigid-body engine with Star Wars narrative-face adapter.
 * Free rolls are decided by the actual upper faces. Committed checks are replays only.
 */
public final class NarrativeDiceBridge {
    private static final String[] TYPES={"ability","proficiency","difficulty","challenge","boost","setback"};
    private static final String[][] MARKS={
        {"","S","S","SS","A","A","SA","AA"},
        {"","S","S","SS","SS","A","SA","SA","SA","AA","AA","R"},
        {"","F","FF","T","T","T","TT","FT"},
        {"","F","F","FF","FF","T","T","FT","FT","TT","TT","D"},
        {"","","S","SA","AA","A"},
        {"","","F","F","T","T"}
    };
    private final Activity activity;
    private final WebView webView;
    private final AtomicBoolean busy=new AtomicBoolean(false);
    private Dialog active;
    private volatile boolean closed;
    NarrativeDiceBridge(Activity activity,WebView webView){this.activity=activity;this.webView=webView;}
    private static int kind(String type){for(int i=0;i<TYPES.length;i++)if(TYPES[i].equals(type))return i;throw new IllegalArgumentException("Tipo de dado inválido.");}
    private static String fail(String msg){try{return new JSONObject().put("ok",false).put("message",msg).toString();}catch(Exception e){return "{\"ok\":false}";}}
    private static String ok(){return "{\"ok\":true}";}
    private static final SecureRandom RANDOM=new SecureRandom();
    private static List<Integer> poolKinds(JSONObject pool)throws Exception{
        ArrayList<Integer> kinds=new ArrayList<>();
        for(int k=0;k<TYPES.length;k++){
            double n=pool.optDouble(TYPES[k],0);
            if(!Double.isFinite(n)||n!=Math.floor(n)||n<0||n>12)throw new IllegalArgumentException("Parada inválida.");
            for(int i=0;i<(int)n;i++)kinds.add(k);
        }
        if(kinds.size()>36)throw new IllegalArgumentException("A bandeja física aceita até 36 dados.");
        return kinds;
    }
    private static PhysicalDiceEngine.Session sessionFor(List<Integer> kinds,long seed){
        StringBuilder formula=new StringBuilder();
        for(int k:kinds){if(formula.length()>0)formula.append('+');formula.append('d').append(MARKS[k].length);}
        return PhysicalDiceEngine.create(DiceRollSpec.parse(formula.toString(),"Normal"),seed);
    }
    private static JSONArray faceReceipt(PhysicalDiceEngine.Session session,List<Integer> kinds)throws Exception{
        JSONArray faces=new JSONArray();List<Integer> upper=session.physicalFaces();
        for(int i=0;i<upper.size();i++)faces.put(new JSONObject().put("type",TYPES[kinds.get(i)]).put("index",upper.get(i)-1));
        return faces;
    }
    // The engine resolves real upper faces before any rules transaction. The visual dialog
    // replays the identical initial conditions, never forces the previously generated faces.
    @JavascriptInterface public String simulate(String raw){
        try{
            if(closed)throw new IllegalStateException("Bandeja física indisponível.");
            List<Integer> kinds=poolKinds(new JSONObject(raw));
            long seed=RANDOM.nextLong();
            if(kinds.isEmpty())return new JSONObject().put("ok",true).put("seed",Long.toString(seed)).put("faces",new JSONArray()).toString();
            PhysicalDiceEngine.Session session=sessionFor(kinds,seed);
            for(int i=0;i<1600&&!session.isComplete();i++)session.step();
            if(!session.isComplete())throw new IllegalStateException("Dados não estabilizaram.");
            return new JSONObject().put("ok",true).put("seed",Long.toString(seed)).put("faces",faceReceipt(session,kinds)).put("physicsSteps",session.steps()).toString();
        }catch(Exception e){return fail(e.getMessage());}
    }
    @JavascriptInterface public String replay(String requestId,String raw,String seed,String title,String summary){
        try{
            JSONArray faces=new JSONArray(raw);ArrayList<Integer> kinds=new ArrayList<>(),targets=new ArrayList<>();
            for(int i=0;i<faces.length();i++){JSONObject f=faces.getJSONObject(i);int k=kind(f.getString("type")),value=f.getInt("index")+1;if(value<1||value>MARKS[k].length)throw new IllegalArgumentException("Face inválida.");kinds.add(k);targets.add(value);}
            return launch(requestId,kinds,targets,title,summary,true,Long.parseLong(seed));
        }catch(Exception e){return fail(e.getMessage());}
    }
    @JavascriptInterface public String roll(String requestId,String raw,String title,String summary,String status){
        try{
            JSONArray faces=new JSONArray(raw);ArrayList<Integer> kinds=new ArrayList<>(),targets=new ArrayList<>();
            for(int i=0;i<faces.length();i++){JSONObject f=faces.getJSONObject(i);int k=kind(f.getString("type")),value=f.getInt("index")+1;if(value<1||value>MARKS[k].length)throw new IllegalArgumentException("Face inválida.");kinds.add(k);targets.add(value);}
            return launch(requestId,kinds,targets,title,summary,true,null);
        }catch(Exception e){return fail(e.getMessage());}
    }
    @JavascriptInterface public String rollFree(String requestId,String raw,String title){
        try{
            JSONObject pool=new JSONObject(raw);ArrayList<Integer> kinds=new ArrayList<>();
            for(int k=0;k<TYPES.length;k++){int n=pool.optInt(TYPES[k],0);if(n<0||n>12)throw new IllegalArgumentException("Parada inválida.");for(int i=0;i<n;i++)kinds.add(k);}
            return launch(requestId,kinds,null,title,"",false,null);
        }catch(Exception e){return fail(e.getMessage());}
    }
    private String launch(String id,List<Integer> kinds,List<Integer> targets,String title,String summary,boolean replay,Long physicalSeed){
        if(closed||id==null||!id.matches("[A-Za-z0-9_-]{1,100}"))return fail("Sessão de dados inválida.");
        if(kinds.isEmpty()||kinds.size()>36)return fail("A bandeja física aceita de 1 a 36 dados.");
        if(!busy.compareAndSet(false,true))return fail("Já existe uma rolagem em andamento.");
        activity.runOnUiThread(()->{try{show(id,kinds,targets,title,summary,replay,physicalSeed);}catch(Exception e){busy.set(false);emit(id,false,null,e.getMessage());}});
        return ok();
    }
    private void show(String id,List<Integer> kinds,List<Integer> targets,String title,String summary,boolean replay,Long physicalSeed){
        if(closed||activity.isFinishing()){busy.set(false);emit(id,false,null,"Tela indisponível.");return;}
        long seed=physicalSeed==null?RANDOM.nextLong():physicalSeed;
        PhysicalDiceEngine.Session session=sessionFor(kinds,seed);
        Dialog dialog=new Dialog(activity);active=dialog;dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setCancelable(false);
        LinearLayout root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(12),dp(18),dp(12),dp(18));root.setBackgroundColor(Color.rgb(11,20,29));
        TextView heading=label(title==null?"DADOS NARRATIVOS":title,20,Color.WHITE);root.addView(heading);
        TextView sub=label(replay?(physicalSeed==null?"REPLAY DE RECIBO LEGADO":"REPLAY FÍSICO • MESMA TRAJETÓRIA E SEED"):"ROLAGEM FÍSICA • A FACE SUPERIOR DECIDE",12,0xffa8d8e6);root.addView(sub);
        Button help=new Button(activity);help.setText("?  LEGENDA DOS SÍMBOLOS");root.addView(help);
        help.setOnClickListener(v->new android.app.AlertDialog.Builder(activity).setTitle("Símbolos narrativos")
            .setView(Dice3DView.narrativeLegend(activity)).setPositiveButton("FECHAR",null).show());
        Dice3DView view=new Dice3DView(activity);view.setSession(session);root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        for(int i=0;i<session.bodies.size();i++){
            PhysicalDiceEngine.DieBody body=session.bodies.get(i);int k=kinds.get(i);DiceAppearance style=appearance(k);
            for(int f=0;f<MARKS[k].length;f++)style.faceLabels.put(f+1,MARKS[k][f]);
            view.setAppearance(body.id,style);
            if(replay&&physicalSeed==null)body.replayFaceValue=targets.get(i);
        }
        TextView result=label("Dados em movimento…",16,Color.WHITE);root.addView(result);
        Button details=new Button(activity);details.setText("CONFERIR FACES E CANCELAMENTOS");details.setVisibility(android.view.View.GONE);root.addView(details);
        Button apply=new Button(activity);apply.setText(replay?"CONTINUAR":"APLICAR RESULTADO");apply.setVisibility(android.view.View.GONE);root.addView(apply);
        Button cancel=new Button(activity);cancel.setText(replay?"VOLTAR AO JOGO":"CANCELAR SEM GRAVAR");root.addView(cancel);
        dialog.setContentView(root);
        Window window=dialog.getWindow();if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.rgb(11,20,29)));window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
        AtomicBoolean settled=new AtomicBoolean(false),finished=new AtomicBoolean(false);final JSONArray[] receipt={null};
        details.setOnClickListener(v->{if(receipt[0]!=null)showReceipt(receipt[0]);});
        view.setOnDieSelectedListener(index->{if(receipt[0]!=null&&index>=0&&index<receipt[0].length())try{
            JSONObject f=receipt[0].getJSONObject(index);int k=kind(f.getString("type"));String marks=MARKS[k][f.getInt("index")];
            new android.app.AlertDialog.Builder(activity).setTitle("Dado "+(index+1)+" · "+DIE_NAMES[k])
                .setView(Dice3DView.narrativeReceipt(activity,new String[]{marks},new String[]{describe(marks)}))
                .setPositiveButton("FECHAR",null).show();
        }catch(Exception e){android.util.Log.w("NarrativeDice","Face indisponível",e);}});
        Runnable dismiss=()->{if(finished.compareAndSet(false,true)){dialog.dismiss();}};
        dialog.setOnDismissListener(d->{active=null;busy.set(false);if(!finished.get())finished.set(true);emit(id,false,null,"Rolagem encerrada sem aplicação.");});
        apply.setOnClickListener(v->{if(!settled.get()||receipt[0]==null)return;if(finished.compareAndSet(false,true)){dialog.setOnDismissListener(null);dialog.dismiss();active=null;busy.set(false);emit(id,true,receipt[0],null);}});
        cancel.setOnClickListener(v->dismiss.run());
        final long[] last={System.nanoTime()};final double[] accumulator={0};
        Runnable ticker=new Runnable(){public void run(){if(finished.get()||!dialog.isShowing())return;
            long now=System.nanoTime();accumulator[0]+=Math.min(.055,(now-last[0])/1e9);last[0]=now;int steps=0;
            while(accumulator[0]>=PhysicalDiceEngine.FIXED_DT&&steps++<8&&!session.isComplete()){session.step();accumulator[0]-=PhysicalDiceEngine.FIXED_DT;}
            view.invalidate();
            if(!session.isComplete()){view.postOnAnimation(this);return;}
            try{
                JSONArray faces=new JSONArray();List<Integer> upper=session.physicalFaces();
                for(int i=0;i<upper.size();i++){int k=kinds.get(i),index=upper.get(i)-1;
                    if(index<0||index>=MARKS[k].length||(replay&&upper.get(i).intValue()!=targets.get(i).intValue()))throw new IllegalStateException("Face física divergente.");
                    faces.put(new JSONObject().put("type",TYPES[k]).put("index",index));}
                receipt[0]=faces;settled.set(true);result.setText(summary(faces));details.setVisibility(android.view.View.VISIBLE);
                apply.setVisibility(android.view.View.VISIBLE);
                // Keep the receipt visible until the player explicitly continues.
            }catch(Exception e){result.setText("Falha na validação da rolagem: "+e.getMessage());}
        }};
        dialog.setOnShowListener(d->{Window w=dialog.getWindow();if(w!=null)w.setLayout(-1,-1);last[0]=System.nanoTime();view.postOnAnimation(ticker);});
        dialog.show();
    }
    private static final String[] DIE_NAMES={"Habilidade","Proficiência","Dificuldade","Desafio","Impulso","Contratempo"};
    private static final String[] SYMBOL_NAMES={"Sucesso","Falha","Vantagem","Ameaça","Triunfo","Desespero"};
    private static final String SYMBOL_CODES="SFATRD";
    private static String describe(String marks){
        if(marks.isEmpty())return "Face em branco";
        StringBuilder s=new StringBuilder();
        for(char m:marks.toCharArray()){if(s.length()>0)s.append(" + ");s.append(SYMBOL_NAMES[SYMBOL_CODES.indexOf(m)]);}
        return s.toString();
    }
    private int[] counts(JSONArray faces)throws Exception{
        int[] n=new int[6];
        for(int i=0;i<faces.length();i++){JSONObject f=faces.getJSONObject(i);String marks=MARKS[kind(f.getString("type"))][f.getInt("index")];
            for(char m:marks.toCharArray())n[SYMBOL_CODES.indexOf(m)]++;
        }
        return n;
    }
    private String summary(JSONArray faces)throws Exception{
        int[] n=counts(faces);int s=n[0]+n[4]-n[1]-n[5],a=n[2]-n[3];
        return (s>0?"SUCESSO · "+s+" sucesso(s)":s<0?"FALHA · "+(-s)+" falha(s)":"FALHA · sem sucessos líquidos")
            +"\n"+(a>0?a+" vantagem(ns)":a<0?(-a)+" ameaça(s)":"Sem vantagens ou ameaças líquidas")
            +" · "+n[4]+" triunfo(s) · "+n[5]+" desespero(s)";
    }
    private void showReceipt(JSONArray faces){
        try{
            String[] marks=new String[faces.length()],labels=new String[faces.length()];
            for(int i=0;i<faces.length();i++){JSONObject f=faces.getJSONObject(i);int k=kind(f.getString("type"));marks[i]=MARKS[k][f.getInt("index")];labels[i]=(i+1)+". "+DIE_NAMES[k]+" — "+describe(marks[i]);}
            int[] n=counts(faces);int success=n[0]+n[4],failure=n[1]+n[5];
            String explanation="Sucessos: "+success+" (inclui triunfos) · Falhas: "+failure+" (inclui desesperos)\n"
                +"Pares cancelados: "+Math.min(success,failure)+" sucesso/falha; "+Math.min(n[2],n[3])+" vantagem/ameaça.\n"
                +"Triunfos e desesperos mantêm seus efeitos especiais.\n\n"+summary(faces);
            LinearLayout layout=new LinearLayout(activity);layout.setOrientation(LinearLayout.VERTICAL);
            TextView header=label(explanation,14,Color.WHITE);header.setBackgroundColor(0xff182630);layout.addView(header);
            layout.addView(Dice3DView.narrativeReceipt(activity,marks,labels));
            android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(layout);
            new android.app.AlertDialog.Builder(activity).setTitle("Resultado por dado").setView(scroll).setPositiveButton("FECHAR",null).show();
        }catch(Exception e){android.util.Log.w("NarrativeDice","Recibo indisponível",e);}
    }
    private DiceAppearance appearance(int k){DiceAppearance d=DiceAppearance.preset("obsidian");d.material="plastic";d.shine=.86f;d.wear=.02f;d.edgeWidth=.55f;d.pattern="smooth";d.quality="high";d.numberColor=0xfff7f4e9;String type=TYPES[k];
        switch(type){case "ability":d.baseColor=0xff139d58;d.edgeColor=0xff78e8ad;break;case "proficiency":d.baseColor=0xffdca619;d.edgeColor=0xffffdf76;d.numberColor=0xff222c35;break;case "difficulty":d.baseColor=0xff7136ac;d.edgeColor=0xffbd98ef;break;case "challenge":d.baseColor=0xffc2313b;d.edgeColor=0xffff8990;break;case "boost":d.baseColor=0xff4cb9d8;d.edgeColor=0xffb2f0ff;d.numberColor=0xff173746;break;default:d.baseColor=0xff252932;d.edgeColor=0xff8b9ca5;}
        return d;
    }
    private TextView label(String text,int size,int color){TextView v=new TextView(activity);v.setText(text);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER);v.setPadding(dp(6),dp(7),dp(6),dp(7));return v;}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private void emit(String id,boolean ok,JSONArray faces,String message){
        if(closed)return;try{JSONObject event=new JSONObject().put("requestId",id).put("ok",ok);if(faces!=null)event.put("faces",faces);if(message!=null)event.put("message",message);
            webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('braseiroStarWarsDiceEvent',{detail:"+event.toString()+"}));",null);
        }catch(Exception e){android.util.Log.w("NarrativeDice","Falha ao devolver rolagem",e);}
    }
    void shutdown(){closed=true;if(active!=null)active.dismiss();active=null;busy.set(false);}
}
