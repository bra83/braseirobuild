package com.braseiro.starwarsedge;
import java.util.*;
public final class NativeNarrativeDiceRegression {
  static void verify(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  static void finish(PhysicalDiceEngine.Session s){
    for(int i=0;i<1600&&!s.isComplete();i++)s.step();
    verify(s.isComplete(),"physical simulation did not settle");
  }
  public static void main(String[] args){
    int n=0;
    for(int sides:new int[]{6,8,12})for(int face=1;face<=sides;face++){
      PhysicalDiceEngine.Session replay=PhysicalDiceEngine.create(DiceRollSpec.parse("d"+sides,"Normal"),31L+face);
      replay.bodies.get(0).replayFaceValue=face;
      finish(replay);verify(replay.physicalFaces().get(0)==face,"replay face "+sides+"/"+face);n++;
    }
    Set<String> results=new HashSet<>();
    for(int i=0;i<20;i++){
      DiceRollSpec spec=DiceRollSpec.parse("d8+d12+d8+d12+d6+d6","Normal");
      PhysicalDiceEngine.Session a=PhysicalDiceEngine.create(spec,101L+i),b=PhysicalDiceEngine.create(spec,101L+i);
      finish(a);finish(b);
      verify(a.physicalFaces().equals(b.physicalFaces()),"deterministic seed replay");
      verify(a.bodies.stream().allMatch(d->d.replayFaceValue==0),"free dice must not have targeted faces");
      results.add(a.physicalFaces().toString());
      for(int j=0;j<a.bodies.size();j++){PhysicalDiceEngine.DieBody d=a.bodies.get(j);verify(d.rawTopValue()==a.physicalFaces().get(j),"upper face is authoritative");}
    }
    verify(results.size()>1,"physical outcomes must vary");
    System.out.println("PASS "+n+" geometric face replays and 20 mixed native physics sessions, each repeated with identical seed.");
  }
}
