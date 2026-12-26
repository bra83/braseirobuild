package com.braseiro.dnd5e;
import org.json.JSONObject;
final class RemoteMasterTransportPolicy {
 private RemoteMasterTransportPolicy(){}
 static String singleAttemptBudgetProblem(int callsLeft,long charsLeft,int needed){
  int required=Math.max(0,needed);
  if(callsLeft<1)return "Limite local atingido: saldo de chamadas esgotado (0 disponíveis; necessária 1 chamada). Abra Orçamento em Config.";
  if(charsLeft<required){
   long deficit=required-charsLeft;
   return "Limite local atingido: saldo de entrada insuficiente ("+Math.max(0L,charsLeft)+" disponíveis; necessários "+required+"; faltam "+deficit+" caracteres). Abra Orçamento em Config.";
  }
  return "";
 }
 static String budgetProblem(int callsLeft,long charsLeft,int first,int retry){
  int needed=retry>0?retry:Math.max(0,first);
  return singleAttemptBudgetProblem(callsLeft,charsLeft,needed);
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