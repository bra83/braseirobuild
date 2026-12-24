package com.braseiro.dnd5e;
import org.json.JSONObject;
final class RemoteMasterTransportPolicy {
 private RemoteMasterTransportPolicy(){}
 static String budgetProblem(int callsLeft,long charsLeft,int first,int retry){
  if(callsLeft<2)return "Limite diário local de chamadas insuficiente para nova tentativa. Consulte Config.";
  long needed=(long)first+retry;
  if(charsLeft<needed)return "Limite diário local de entrada insuficiente. Faltam "+(needed-charsLeft)+" caracteres. Consulte Config.";
  return "";
 }
 static boolean retryableHttp(int code){return code==408||code==429||code==500||code==502||code==503||code==504;}
 static boolean tryDirectRecovery(boolean orchestrated,boolean transientFailure){return orchestrated&&transientFailure;}
 static boolean expired(long started,long progress,long now){return expired(started,progress,now,false);}
 static boolean expired(long started,long progress,long now,boolean bufferedBatch){return now-started>=360000L||now-Math.max(started,progress)>=(bufferedBatch?240000L:180000L);}
 static boolean completeEnvelope(String raw){
  if(raw==null)return false;
  String text=raw.trim();
  if(text.startsWith("```")){int start=text.indexOf('\n'),end=text.lastIndexOf("```");if(start<0||end<=start)return false;text=text.substring(start+1,end).trim();}
  if(!text.startsWith("{")||!text.endsWith("}"))return false;
  try{
   org.json.JSONTokener parser=new org.json.JSONTokener(text);
   Object value=parser.nextValue();
   if(!(value instanceof JSONObject)||parser.nextClean()!=0)return false;
   Object narration=((JSONObject)value).opt("narration");
   return narration instanceof String&&!((String)narration).trim().isEmpty();
  }catch(Exception e){return false;}
 }
}