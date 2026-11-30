package com.braseiro.dnd5e;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public final class PortraitStorageDurabilityRobolectricTest {
 @Test public void sceneRequestReplacesStaleHeroAndNpcTargets(){
  Context c=RuntimeEnvironment.getApplication();
  android.content.SharedPreferences p=c.getSharedPreferences("image_destination_test",Context.MODE_PRIVATE);
  p.edit().clear().commit();
  assertTrue(ImageRequestDestination.beginPortrait(p,"HERO",91,"91","Kvothe","dnd"));
  String hero=ImageRequestDestination.snapshot(p);
  assertTrue(ImageRequestDestination.isPortrait(p));
  assertTrue(ImageRequestDestination.beginScene(p,"DO40-current"));
  String scene=ImageRequestDestination.snapshot(p);
  assertFalse(ImageRequestDestination.isPortrait(p));assertFalse(p.contains(ImageRequestDestination.ID));
  assertFalse(ImageRequestDestination.matches(p,hero));assertTrue(ImageRequestDestination.matches(p,scene));
  ImageRequestDestination.clearPortraitIfCurrent(p,hero);
  assertEquals("DO40-current",p.getString(ImageRequestDestination.SCENE,""));
  assertTrue(ImageRequestDestination.beginPortrait(p,"NPC",7,"npc-7","Kote","dnd"));
  String npc=ImageRequestDestination.snapshot(p);
  assertFalse(p.contains(ImageRequestDestination.SCENE));assertTrue(ImageRequestDestination.isPortrait(p));
  ImageRequestDestination.clearSceneIfCurrent(p,scene);
  assertTrue(ImageRequestDestination.matches(p,npc));
  assertTrue(ImageRequestDestination.beginScene(p,"DO40-next"));
  assertFalse(p.contains("pending_npc_portrait_id"));assertFalse(ImageRequestDestination.isPortrait(p));
 }
 @Test public void legacyConflictGivesExplicitScenePriority(){
  Context c=RuntimeEnvironment.getApplication();
  android.content.SharedPreferences p=c.getSharedPreferences("legacy_image_destination_test",Context.MODE_PRIVATE);
  p.edit().clear().putString(ImageRequestDestination.TYPE,"HERO").putLong(ImageRequestDestination.ID,99)
      .putString(ImageRequestDestination.SCENE,"saved-scene").commit();
  assertFalse(ImageRequestDestination.isPortrait(p));
  assertEquals("legacy-scene:saved-scene",ImageRequestDestination.snapshot(p));
  ImageRequestDestination.clearSceneIfCurrent(p,ImageRequestDestination.snapshot(p));
  assertFalse(p.contains(ImageRequestDestination.ID));assertFalse(p.contains(ImageRequestDestination.SCENE));
 }
 @Test public void queuedImageKeepsOriginalDestination()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  android.content.SharedPreferences p=c.getSharedPreferences("settings",Context.MODE_PRIVATE);
  p.edit().clear().commit();
  ImageRequestDestination.beginScene(p,"first");
  String request=ImageRequestDestination.snapshot(p);
  Bitmap b=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
  ByteArrayOutputStream png=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.PNG,100,png);b.recycle();
  Uri u=ImageStorageManager.importImage(c,new ByteArrayInputStream(png.toByteArray()),"image/png","scene_images","route_test",12);
  String token=PendingImageImportStore.enqueue(c,u,request);
  ImageRequestDestination.beginPortrait(p,"HERO",11,"11","Kvothe","dnd");
  PendingImageImportStore.Claimed item=PendingImageImportStore.claimWithDestination(c,token);
  assertNotNull(item);assertEquals(request,item.destination);assertFalse(ImageRequestDestination.matches(p,item.destination));
  assertNull(PendingImageImportStore.claimWithDestination(c,token));
  p.edit().clear().commit();
 }
 @Test public void newPortraitDoesNotEvictOlderNpcPortrait()throws Exception{
  Context context=RuntimeEnvironment.getApplication();
  Bitmap b=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
  ByteArrayOutputStream png=new ByteArrayOutputStream();
  assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,png));b.recycle();
  byte[] bytes=png.toByteArray();
  String suffix=Long.toString(System.nanoTime());
  Uri bast=ImageStorageManager.importImage(context,new ByteArrayInputStream(bytes),"image/png","npc_avatars","bast_"+suffix,1);
  Uri kote=ImageStorageManager.importImage(context,new ByteArrayInputStream(bytes),"image/png","npc_avatars","kote_"+suffix,1);
  assertTrue(ImageStorageManager.isReadable(context,bast));
  assertTrue(ImageStorageManager.isReadable(context,kote));
  assertNotEquals(bast,kote);
 }
}