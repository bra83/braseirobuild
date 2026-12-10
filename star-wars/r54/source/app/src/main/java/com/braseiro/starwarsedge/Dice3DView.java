package com.braseiro.starwarsedge;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.view.View;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

/**
 * Renderizador projetivo nativo, portado da mesa física madura do Braseiro GURPS.
 * A malha e a orientação desenhadas são as mesmas que produzem a face autoritativa.
 */
public final class Dice3DView extends View {
    private PhysicalDiceEngine.Session session;
    private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG),edge=new Paint(Paint.ANTI_ALIAS_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG),shadow=new Paint(Paint.ANTI_ALIAS_FLAG),fx=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final HashMap<Integer,DiceAppearance> appearances=new HashMap<Integer,DiceAppearance>();
    private final HashMap<String,Bitmap> bitmapCache=new HashMap<String,Bitmap>();
    private final ArrayList<Particle> particles=new ArrayList<Particle>();
    private final Random visualRandom=new Random(918273L);
    private int quality=2; private String qualityMode="auto"; private long lastFrameNs=0; private double frameEmaMs=16; private int frameCount=0;
    private final PhysicalDiceEngine.Vec3 camera=new PhysicalDiceEngine.Vec3(0,-8.8,6.4),target=new PhysicalDiceEngine.Vec3(0,0,.75),worldUp=new PhysicalDiceEngine.Vec3(0,0,1);
    private PhysicalDiceEngine.Vec3 camForward,camRight,camUp;
    private double focal=700;

    public Dice3DView(Context c){super(c);setLayerType(View.LAYER_TYPE_HARDWARE,null);setBackgroundColor(Color.TRANSPARENT);fill.setStyle(Paint.Style.FILL);edge.setStyle(Paint.Style.STROKE);text.setTextAlign(Paint.Align.CENTER);shadow.setStyle(Paint.Style.FILL);rebuildCamera();}
    public void setSession(PhysicalDiceEngine.Session s){session=s;invalidate();}
    public PhysicalDiceEngine.Session getSession(){return session;}
    public void setAppearance(int bodyId,DiceAppearance d){/*BR_JSON_WRAP*/try{appearances.put(bodyId,d==null?DiceAppearance.defaults():d);invalidate();}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}
    public int visualQuality(){return quality;}
    public String visualQualityLabel(){return quality>=2?"alta":quality==1?"média":"econômica";}
    private void rebuildCamera(){camForward=target.sub(camera).normalized();camRight=camForward.cross(worldUp).normalized();camUp=camRight.cross(camForward).normalized();}

    @Override protected void onSizeChanged(int w,int h,int ow,int oh){focal=Math.max(430,Math.min(w,h)*1.18);}
    @Override protected void onDraw(Canvas c){super.onDraw(c);long now=System.nanoTime();if(lastFrameNs>0){double ms=(now-lastFrameNs)/1e6;frameEmaMs=frameEmaMs*.94+ms*.06;frameCount++;if("auto".equalsIgnoreCase(qualityMode)&&frameCount%45==0){if(frameEmaMs>25&&quality>0)quality--;else if(frameEmaMs<14.5&&quality<2)quality++;}}lastFrameNs=now;
        drawFloor(c);if(session!=null){for(PhysicalDiceEngine.DieBody d:session.bodies)drawShadow(c,d);ArrayList<FaceDraw> faces=new ArrayList<FaceDraw>();for(PhysicalDiceEngine.DieBody d:session.bodies)collectFaces(d,faces);Collections.sort(faces,new Comparator<FaceDraw>(){public int compare(FaceDraw a,FaceDraw b){return Double.compare(b.depth,a.depth);}});for(FaceDraw f:faces)drawFace(c,f);}drawParticles(c);}

    private void drawFloor(Canvas c){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.argb(24,10,9,8));c.drawRect(0,0,getWidth(),getHeight(),p);if(quality==0||session==null)return;double hw=Math.max(3.7,session.halfWidth),hd=Math.max(2.6,session.halfDepth);Path plane=new Path();PointF a=project(new PhysicalDiceEngine.Vec3(-hw,-hd,0)),b=project(new PhysicalDiceEngine.Vec3(hw,-hd,0)),d=project(new PhysicalDiceEngine.Vec3(hw,hd,0)),e=project(new PhysicalDiceEngine.Vec3(-hw,hd,0));if(a==null||b==null||d==null||e==null)return;plane.moveTo(a.x,a.y);plane.lineTo(b.x,b.y);plane.lineTo(d.x,d.y);plane.lineTo(e.x,e.y);plane.close();RectF bounds=new RectF();plane.computeBounds(bounds,true);p.setShader(new LinearGradient(bounds.left,bounds.top,bounds.left,bounds.bottom,Color.argb(165,36,31,27),Color.argb(178,22,20,18),Shader.TileMode.CLAMP));c.drawPath(plane,p);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,getResources().getDisplayMetrics().density*.65f));p.setColor(Color.argb(60,190,156,96));c.drawPath(plane,p);if(quality>=2){p.setStrokeWidth(Math.max(.7f,getResources().getDisplayMetrics().density*.48f));p.setColor(Color.argb(38,220,190,120));int xLines=Math.max(6,(int)Math.ceil(hw*2));for(int i=1;i<xLines;i++){double x=-hw+(2*hw*i/xLines);PointF p1=project(new PhysicalDiceEngine.Vec3(x,-hd+.08,.005)),p2=project(new PhysicalDiceEngine.Vec3(x,hd-.08,.005));if(p1!=null&&p2!=null)c.drawLine(p1.x,p1.y,p2.x,p2.y,p);}int yLines=Math.max(5,(int)Math.ceil(hd*2));for(int i=1;i<yLines;i++){double y=-hd+(2*hd*i/yLines);PointF p1=project(new PhysicalDiceEngine.Vec3(-hw+.08,y,.005)),p2=project(new PhysicalDiceEngine.Vec3(hw-.08,y,.005));if(p1!=null&&p2!=null)c.drawLine(p1.x,p1.y,p2.x,p2.y,p);}}}
    private void drawShadow(Canvas c,PhysicalDiceEngine.DieBody d){PointF p=project(new PhysicalDiceEngine.Vec3(d.position.x,d.position.y,.015));if(p==null)return;PointF px=project(new PhysicalDiceEngine.Vec3(d.position.x+d.scale,d.position.y,.015));if(px==null)return;float r=Math.max(8,Math.abs(px.x-p.x));float height=(float)Math.max(0,d.position.z-d.scale);float alpha=(float)(88/(1+height*.8));shadow.setColor(Color.argb((int)alpha,0,0,0));RectF oval=new RectF(p.x-r*1.12f,p.y-r*.34f,p.x+r*1.12f,p.y+r*.34f);c.drawOval(oval,shadow);}
    private void collectFaces(PhysicalDiceEngine.DieBody body,List<FaceDraw> out){DiceAppearance style=appearances.containsKey(body.id)?appearances.get(body.id):DiceAppearance.defaults();for(PhysicalDiceEngine.Face f:body.mesh.faces){PhysicalDiceEngine.Vec3 center=body.position.add(body.orientation.rotate(f.center.mul(body.scale)));PhysicalDiceEngine.Vec3 normal=body.worldNormal(f);PhysicalDiceEngine.Vec3 toCam=camera.sub(center);if(normal.dot(toCam)<=0)continue;PointF[] pts=new PointF[f.indices.length];double depth=0;boolean valid=true;for(int i=0;i<f.indices.length;i++){PhysicalDiceEngine.Vec3 w=body.worldVertex(f.indices[i]);Projected q=projectFull(w);if(q==null){valid=false;break;}pts[i]=new PointF(q.x,q.y);depth+=q.depth;}if(!valid)continue;out.add(new FaceDraw(body,f,style,pts,center,normal,depth/f.indices.length));}}
    private void drawFace(Canvas c,FaceDraw fd){Path path=new Path();path.moveTo(fd.points[0].x,fd.points[0].y);for(int i=1;i<fd.points.length;i++)path.lineTo(fd.points[i].x,fd.points[i].y);path.close();float light=(float)Math.max(0,fd.normal.dot(new PhysicalDiceEngine.Vec3(-.35,-.45,.82).normalized()));float facing=(float)Math.max(0,fd.normal.dot(camera.sub(fd.center).normalized()));int base=fd.style.baseColor;float brightness=.57f+.43f*light;int col=scaleColor(base,brightness);int alpha=(int)(255*(1-Math.max(0,Math.min(.82,fd.style.transparency))));fill.setShader(null);if(quality>=1&&fd.style.shine>.28f){RectF bb=bounds(fd.points);int hi=blend(col,Color.WHITE,Math.min(.48f,fd.style.shine*.42f*facing));fill.setShader(new LinearGradient(bb.left,bb.top,bb.right,bb.bottom,hi,col,Shader.TileMode.CLAMP));}else fill.setColor(withAlpha(col,alpha));fill.setAlpha(alpha);c.drawPath(path,fill);fill.setShader(null);drawPattern(c,path,fd);boolean custom=drawFaceImage(c,path,fd);edge.setStrokeWidth(Math.max(.7f,fd.style.edgeWidth*getResources().getDisplayMetrics().density));edge.setColor(withAlpha(fd.style.edgeColor,Math.max(105,alpha)));c.drawPath(path,edge);drawLabel(c,fd,custom);}
    private void drawPattern(Canvas c,Path clip,FaceDraw fd){if(quality==0)return;String p=fd.style.pattern==null?"":fd.style.pattern.toLowerCase();if((p.length()==0||"smooth".equals(p))&&fd.style.wear<.2f)return;RectF b=bounds(fd.points);c.save();c.clipPath(clip);Paint q=new Paint(Paint.ANTI_ALIAS_FLAG);q.setStrokeWidth(1.2f);long seed=fd.body.id*1009L+fd.face.value*7919L;Random r=new Random(seed);int count=quality>=2?10:5;float wear=fd.style.wear;if("speckled".equals(p)||wear>.35f){q.setColor(Color.argb((int)(18+wear*45),255,255,255));for(int i=0;i<count;i++){float x=b.left+r.nextFloat()*b.width(),y=b.top+r.nextFloat()*b.height();c.drawCircle(x,y,1+r.nextFloat()*2,q);}}if("grain".equals(p)||"brushed".equals(p)){q.setColor(Color.argb("brushed".equals(p)?35:24,255,255,255));for(int i=0;i<(quality>=2?6:3);i++){float y=b.top+(i+1)*b.height()/7;c.drawLine(b.left,y,b.right,y+(r.nextFloat()-.5f)*8,q);}}if("cracked".equals(p)||wear>.68f){q.setColor(Color.argb(60,10,10,10));for(int i=0;i<3;i++){float x=b.centerX(),y=b.centerY();c.drawLine(x,y,b.left+r.nextFloat()*b.width(),b.top+r.nextFloat()*b.height(),q);}}c.restore();}
    private boolean drawFaceImage(Canvas c,Path clip,FaceDraw fd){String uri=fd.style.imageForFace(fd.face.value);if(uri==null||uri.length()==0)return false;Bitmap bm=bitmap(uri);if(bm==null)return false;RectF full=bounds(fd.points),b=new RectF(full);float pad=Math.min(b.width(),b.height())*.16f;b.inset(pad,pad);c.save();c.clipPath(clip);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);p.setAlpha(228);c.drawBitmap(bm,null,b,p);c.restore();return true;}
    private void drawLabel(Canvas c,FaceDraw fd,boolean customImage){if(fd.style.faceLabels.containsKey(fd.face.value)){drawNarrativeMarks(c,fd,fd.style.faceLabels.get(fd.face.value));return;}PointF pc=project(fd.center);if(pc==null)return;RectF b=bounds(fd.points);float baseSize=Math.max(9,Math.min(b.width(),b.height())*.43f);int value=fd.face.value;String label=fd.body.displayValue(fd.face);String special=fd.style.labelForFace(value);if(fd.body.themeSides==20){if(value==1&&fd.style.faceOneGlyph!=null&&fd.style.faceOneGlyph.trim().length()>0)special=fd.style.faceOneGlyph.trim();if(value==20&&fd.style.maxFaceGlyph!=null&&fd.style.maxFaceGlyph.trim().length()>0)special=fd.style.maxFaceGlyph.trim();}
        text.setTypeface(fd.style.typeface());text.setColor(fd.style.numberColor);text.setShadowLayer(2.4f,0,1.2f,Color.argb(190,0,0,0));
        if(customImage){text.setTextSize(Math.max(8,baseSize*.30f));text.setTextAlign(Paint.Align.RIGHT);c.drawText(label,b.right-Math.max(4,b.width()*.08f),b.bottom-Math.max(3,b.height()*.05f),text);text.setTextAlign(Paint.Align.CENTER);}
        else if(special!=null&&special.length()>0){text.setTextSize(baseSize*.80f);c.drawText(special,pc.x,pc.y+baseSize*.15f,text);text.setTextSize(Math.max(8,baseSize*.28f));c.drawText(label,pc.x,pc.y+baseSize*.55f,text);}
        else{text.setTextSize(baseSize);Paint.FontMetrics fm=text.getFontMetrics();c.drawText(label,pc.x,pc.y-(fm.ascent+fm.descent)/2,text);}text.clearShadowLayer();}
    // Draw marks in the plane of the physical face rather than as screen-facing decals.
    private void drawNarrativeMarks(Canvas c,FaceDraw fd,String marks){
        if(marks==null||marks.isEmpty())return;
        PhysicalDiceEngine.Vec3 v=fd.body.worldVertex(fd.face.indices[0]).sub(fd.center);
        PhysicalDiceEngine.Vec3 up=v.normalized(),right=up.cross(fd.normal).normalized();
        double radius=v.len();
        // Inscribed circle keeps both marks inside triangular and pentagonal faces.
        double inradius=radius*Math.cos(Math.PI/fd.points.length)*.90;
        PointF[] q=new PointF[4];float[] src={-1,-1,1,-1,1,1,-1,1},dst=new float[8];
        for(int i=0;i<4;i++){q[i]=project(fd.center.add(right.mul(src[2*i]*inradius)).add(up.mul(-src[2*i+1]*inradius)));if(q[i]==null)return;dst[2*i]=q[i].x;dst[2*i+1]=q[i].y;}
        android.graphics.Matrix m=new android.graphics.Matrix();if(!m.setPolyToPoly(src,0,dst,0,4))return;
        Path clip=new Path();clip.moveTo(fd.points[0].x,fd.points[0].y);for(int i=1;i<fd.points.length;i++)clip.lineTo(fd.points[i].x,fd.points[i].y);clip.close();
        c.save();c.clipPath(clip);c.concat(m);drawMarkGroup(c,marks,fd.style.numberColor);c.restore();
    }
    private static void drawMarkGroup(Canvas c,String marks,int color){
        float r=marks.length()>1?.46f:.88f;
        for(int i=0;i<marks.length();i++){c.save();c.translate((i-(marks.length()-1)*.5f)*r*2.12f,0);c.scale(r,r);drawNarrativeGlyph(c,marks.charAt(i),color);c.restore();}
    }
    private static Path burst(int rays,float outer,float inner){
        Path p=new Path();for(int i=0;i<rays*2;i++){double a=-Math.PI/2+i*Math.PI/rays;float r=i%2==0?outer:inner;float x=(float)Math.cos(a)*r,y=(float)Math.sin(a)*r;if(i==0)p.moveTo(x,y);else p.lineTo(x,y);}p.close();return p;
    }
    private static Path failureShape(){
        Path p=new Path();p.moveTo(-.95f,-.76f);p.quadTo(0,-.37f,.95f,-.76f);p.quadTo(.35f,-.03f,0,.96f);p.quadTo(-.35f,-.03f,-.95f,-.76f);p.close();return p;
    }
    // Vector approximations of the reference sheet; the same paths are used in the legend.
    private static void drawNarrativeGlyph(Canvas c,char mark,int color){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(color);p.setStyle(Paint.Style.FILL);
        if(mark=='S'){c.drawPath(burst(8,1f,.32f),p);return;}
        if(mark=='F'){c.drawPath(failureShape(),p);return;}
        if(mark=='A'){
            Path w=new Path();w.moveTo(-.55f,-.87f);w.cubicTo(-1.28f,-.12f,-1.08f,.76f,-.32f,.96f);w.lineTo(0,.62f);w.lineTo(.32f,.96f);w.cubicTo(1.08f,.76f,1.28f,-.12f,.55f,-.87f);w.cubicTo(.83f,-.03f,.64f,.43f,.28f,.42f);w.lineTo(.14f,-.05f);w.lineTo(.38f,-.30f);w.lineTo(.10f,-.26f);w.lineTo(0,-.88f);w.lineTo(-.10f,-.26f);w.lineTo(-.38f,-.30f);w.lineTo(-.14f,-.05f);w.lineTo(-.28f,.42f);w.cubicTo(-.64f,.43f,-.83f,-.03f,-.55f,-.87f);w.close();c.drawPath(w,p);return;
        }
        if(mark=='T'){
            Path gear=new Path();gear.setFillType(Path.FillType.EVEN_ODD);
            for(int i=0;i<24;i++){double a=-Math.PI/2+i*Math.PI/12;float r=(i%4==0||i%4==1)?1f:.76f;float x=(float)Math.cos(a)*r,y=(float)Math.sin(a)*r;if(i==0)gear.moveTo(x,y);else gear.lineTo(x,y);}gear.close();gear.addCircle(0,0,.56f,Path.Direction.CW);gear.addCircle(0,0,.28f,Path.Direction.CW);c.drawPath(gear,p);return;
        }
        if(mark=='R'||mark=='D'){
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.16f);c.drawCircle(0,0,.85f,p);p.setStyle(Paint.Style.FILL);
            c.save();c.scale(.66f,.66f);c.drawPath(mark=='R'?burst(8,1f,.31f):failureShape(),p);c.restore();return;
        }
        if(mark=='L'||mark=='N'){p.setStyle(mark=='L'?Paint.Style.STROKE:Paint.Style.FILL);p.setStrokeWidth(.18f);c.drawCircle(0,0,.68f,p);}
    }
    private java.util.function.IntConsumer dieSelected;
    public void setOnDieSelectedListener(java.util.function.IntConsumer listener){dieSelected=listener;}
    @Override public boolean onTouchEvent(android.view.MotionEvent e){
        if(dieSelected==null)return super.onTouchEvent(e);
        if(e.getAction()==android.view.MotionEvent.ACTION_DOWN)return true;
        if(e.getAction()==android.view.MotionEvent.ACTION_UP){
            if(session!=null&&session.isComplete()){
                ArrayList<FaceDraw> visible=new ArrayList<>();for(PhysicalDiceEngine.DieBody d:session.bodies)collectFaces(d,visible);
                FaceDraw best=null;for(FaceDraw f:visible){boolean inside=false;for(int i=0,j=f.points.length-1;i<f.points.length;j=i++){
                    PointF a=f.points[i],b=f.points[j];if((a.y>e.getY())!=(b.y>e.getY())&&e.getX()<(b.x-a.x)*(e.getY()-a.y)/(b.y-a.y)+a.x)inside=!inside;
                }if(inside&&(best==null||f.depth<best.depth))best=f;}
                if(best!=null){int index=session.bodies.indexOf(best.body);if(index>=0)dieSelected.accept(index);}
            }performClick();return true;
        }return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    public static View narrativeLegend(Context context){
        return narrativeReceipt(context,new String[]{"S","A","R","F","T","D","L","N"},
            new String[]{"Sucesso — realiza a ação; anula uma falha.","Vantagem — benefício adicional, mesmo na falha.","Triunfo — um sucesso e um efeito extraordinário.","Falha — anula um sucesso. Sem sucessos líquidos, a ação falha.","Ameaça — complicação, mesmo no sucesso.","Desespero — uma falha e um efeito extraordinário.","Lado luminoso — ponto da Força.","Lado sombrio — ponto da Força."});
    }
    public static View narrativeReceipt(Context context,String[] marks,String[] labels){
        android.widget.LinearLayout list=new android.widget.LinearLayout(context);list.setOrientation(android.widget.LinearLayout.VERTICAL);list.setPadding(12,8,12,8);
        float density=context.getResources().getDisplayMetrics().density;
        for(int i=0;i<labels.length;i++){
            final String mark=marks[i];android.widget.LinearLayout row=new android.widget.LinearLayout(context);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setPadding(0,4,0,4);
            View glyph=new View(context){@Override protected void onDraw(Canvas canvas){super.onDraw(canvas);canvas.save();canvas.translate(getWidth()*.5f,getHeight()*.5f);float r=Math.min(getWidth(),getHeight())*.42f;canvas.scale(r,r);drawMarkGroup(canvas,mark,0xff1b2731);canvas.restore();}};
            row.addView(glyph,new android.widget.LinearLayout.LayoutParams(Math.round(48*density),Math.round(42*density)));
            android.widget.TextView name=new android.widget.TextView(context);name.setText(labels[i]);name.setTextColor(0xff1b2731);name.setTextSize(15);name.setPadding(8,5,8,5);row.addView(name,new android.widget.LinearLayout.LayoutParams(0,-2,1));list.addView(row);
        }
        list.setBackgroundColor(0xfff3f4f6);return list;
    }
    private Bitmap bitmap(String uri){/*BR_JSON_WRAP*/try{if(bitmapCache.containsKey(uri))return bitmapCache.get(uri);Bitmap bm=null;try{File f=new File(uri);if(f.isFile())bm=BitmapFactory.decodeFile(f.getAbsolutePath());else{InputStream in=getContext().getContentResolver().openInputStream(Uri.parse(uri));if(in!=null){bm=BitmapFactory.decodeStream(in);in.close();}}}catch(Exception error){android.util.Log.w("Dados3D","Não foi possível abrir imagem personalizada do dado.",error);}bitmapCache.put(uri,bm);return bm;}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}
    private RectF bounds(PointF[] p){float l=Float.MAX_VALUE,t=Float.MAX_VALUE,r=-Float.MAX_VALUE,b=-Float.MAX_VALUE;for(PointF q:p){l=Math.min(l,q.x);t=Math.min(t,q.y);r=Math.max(r,q.x);b=Math.max(b,q.y);}return new RectF(l,t,r,b);}
    private PointF project(PhysicalDiceEngine.Vec3 w){Projected p=projectFull(w);return p==null?null:new PointF(p.x,p.y);}
    private Projected projectFull(PhysicalDiceEngine.Vec3 w){PhysicalDiceEngine.Vec3 rel=w.sub(camera);double cx=rel.dot(camRight),cy=rel.dot(camUp),cz=rel.dot(camForward);if(cz<.18)return null;double sessionScale=1.0;if(session!=null&&session.halfWidth>4.0)sessionScale=Math.max(.78,4.0/session.halfWidth);double f=focal*sessionScale/cz;return new Projected((float)(getWidth()*.5+cx*f),(float)(getHeight()*.54-cy*f),cz);}
    private int scaleColor(int c,float s){return Color.argb(Color.alpha(c),clamp255(Color.red(c)*s),clamp255(Color.green(c)*s),clamp255(Color.blue(c)*s));}
    private int blend(int a,int b,float t){return Color.rgb(clamp255(Color.red(a)*(1-t)+Color.red(b)*t),clamp255(Color.green(a)*(1-t)+Color.green(b)*t),clamp255(Color.blue(a)*(1-t)+Color.blue(b)*t));}
    private int withAlpha(int c,int a){return Color.argb(Math.max(0,Math.min(255,a)),Color.red(c),Color.green(c),Color.blue(c));}
    private int clamp255(double v){return (int)Math.max(0,Math.min(255,Math.round(v)));}

    public void triggerOutcome(String critical){particles.clear();String o=critical==null?"":critical.toLowerCase();boolean success=o.contains("20 natural")||o.contains("critical_success")||o.contains("sucesso crítico");boolean failure=o.contains("1 natural")||o.contains("critical_failure")||o.contains("falha crítica");int n=success?28:failure?12:0;if(n==0)return;float cx=getWidth()*.5f,cy=getHeight()*.42f;for(int i=0;i<n;i++){double a=visualRandom.nextDouble()*Math.PI*2;float speed=(float)(40+visualRandom.nextDouble()*170);Particle p=new Particle();p.x=cx;p.y=cy;p.vx=(float)Math.cos(a)*speed;p.vy=(float)Math.sin(a)*speed-(success?70:0);p.life=1;p.gold=success;particles.add(p);}invalidate();}
    private void drawParticles(Canvas c){if(particles.isEmpty())return;for(int i=particles.size()-1;i>=0;i--){Particle p=particles.get(i);p.x+=p.vx/60f;p.y+=p.vy/60f;p.vy+=3.5f;p.life-=.025f;if(p.life<=0){particles.remove(i);continue;}fx.setColor(p.gold?Color.argb((int)(220*p.life),230,190,75):Color.argb((int)(170*p.life),110,90,75));c.drawCircle(p.x,p.y,p.gold?3.2f:4.2f,fx);}if(!particles.isEmpty())postInvalidateOnAnimation();}
    @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();for(Bitmap bm:bitmapCache.values())if(bm!=null&&!bm.isRecycled())bm.recycle();bitmapCache.clear();particles.clear();}
    private static final class Projected{float x,y;double depth;Projected(float x,float y,double d){this.x=x;this.y=y;depth=d;}}
    private static final class FaceDraw{PhysicalDiceEngine.DieBody body;PhysicalDiceEngine.Face face;DiceAppearance style;PointF[] points;PhysicalDiceEngine.Vec3 center,normal;double depth;FaceDraw(PhysicalDiceEngine.DieBody b,PhysicalDiceEngine.Face f,DiceAppearance s,PointF[] p,PhysicalDiceEngine.Vec3 c,PhysicalDiceEngine.Vec3 n,double d){body=b;face=f;style=s;points=p;center=c;normal=n;depth=d;}}
    private static final class Particle{float x,y,vx,vy,life;boolean gold;}
}
