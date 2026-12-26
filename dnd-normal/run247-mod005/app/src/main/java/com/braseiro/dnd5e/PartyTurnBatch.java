package com.braseiro.dnd5e;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Explicit concurrent declarations. The list describes one shared interval,
 * not a chain of automatically executed turns. The original text survives
 * the existing durable turn/roll continuation protocol unchanged. */
final class PartyTurnBatch {
    static final String START="DECLARAÇÕES SIMULTÂNEAS DA COMPANHIA:";
    static final String END="FIM DAS DECLARAÇÕES.";
    private PartyTurnBatch(){}
    static String build(Map<String,String> declarations){
        if(declarations==null||declarations.isEmpty())throw new IllegalArgumentException("Selecione ao menos um personagem.");
        StringBuilder b=new StringBuilder(START).append('\n');
        int n=0;
        for(Map.Entry<String,String> e:declarations.entrySet()){
            String name=oneLine(e.getKey()),action=PartyActionOwnership.stripOwnPrefix(oneLine(e.getValue()),name);
            if(name.isEmpty()||name.contains(":")||action.isEmpty()||action.length()>1200)
                throw new IllegalArgumentException("Informe uma ação válida para "+name+".");
            if(++n>20)throw new IllegalArgumentException("Até 20 personagens por declaração.");
            b.append(n).append(". ").append(name).append(": ").append(action).append('\n');
        }
        if(n==1){Map.Entry<String,String> only=declarations.entrySet().iterator().next();return oneLine(only.getKey())+": "+PartyActionOwnership.stripOwnPrefix(oneLine(only.getValue()),oneLine(only.getKey()));}
        return b.append(END).toString();
    }
    private static String oneLine(String s){return s==null?"":s.replaceAll("[\\r\\n]+"," ").trim();}
    static LinkedHashMap<String,String> parse(String input){
        LinkedHashMap<String,String> result=new LinkedHashMap<>();
        if(input==null)return result;
        int begin=input.indexOf(START);
        if(begin<0)return result;
        String rest=input.substring(begin+START.length());
        int end=rest.indexOf(END);
        if(end>=0)rest=rest.substring(0,end);
        Pattern line=Pattern.compile("^\\s*\\d{1,2}\\.\\s*([^:\\r\\n]{1,80}):\\s*(.*?)\\s*$");
        for(String raw:rest.split("\\r?\\n")){
            if(raw.trim().isEmpty())continue;
            Matcher m=line.matcher(raw);
            if(!m.matches())break;
            String name=m.group(1).trim(),action=m.group(2).trim();
            if(!action.isEmpty()&&!result.containsKey(name)&&result.size()<20)result.put(name,action);
        }
        return result;
    }
    static boolean isBatch(String input){return parse(input).size()>1;}
    static String declarationFor(String input,String name){
        for(Map.Entry<String,String> e:parse(input).entrySet())
            if(SceneSessionContinuity.identity(e.getKey()).equals(SceneSessionContinuity.identity(name)))return e.getValue();
        String s=input==null?"":input.trim();
        int colon=s.indexOf(':');
        if(colon>0&&SceneSessionContinuity.identity(s.substring(0,colon)).equals(SceneSessionContinuity.identity(name)))return s.substring(colon+1).trim();
        return "";
    }
    static String focusAction(String input,JSONArray local){
        if(!isBatch(input))return input==null?"":input;
        for(Map.Entry<String,String> e:parse(input).entrySet())
            if(SceneSessionContinuity.containsName(local,e.getKey()))return e.getKey()+": "+e.getValue();
        return "";
    }
    /** Split provider prose by explicit character vocatives, including local
     * characters sharing one room. A group paragraph is not permission to
     * attribute another hero's success to the character awaiting a die. */
    static Map<String,String> perspectives(String batch,String narration){
        LinkedHashMap<String,StringBuilder> passages=new LinkedHashMap<>();
        for(String name:parse(batch).keySet())passages.put(name,new StringBuilder());
        String speaker="";
        for(String line:(narration==null?"":narration).split("\\r?\\n")){
            String n=SceneSessionContinuity.fold(line);
            if(n.isEmpty())continue;
            if(n.startsWith("enquanto isso")){
                speaker="";
                for(String name:passages.keySet())if(SceneSessionContinuity.mentions(line,name)){speaker=name;break;}
            }else if(n.startsWith("o que voces fazem")||n.startsWith("voces ")){
                speaker="";
            }else{
                String matched="";
                for(String name:passages.keySet()){
                    String f=SceneSessionContinuity.identity(name);
                    if(n.equals(f)||n.startsWith(f+" ")){matched=name;break;}
                }
                if(!matched.isEmpty()){
                    speaker=matched;
                }else{
                    // Check if the line mentions exactly one batch hero (e.g. "Perto do balcão, Kvothe..." or "Kote: — ..., Kvothe.")
                    String solo="";
                    int hits=0;
                    for(String name:passages.keySet()){
                        if(SceneSessionContinuity.mentions(line,name)){solo=name;hits++;}
                    }
                    if(hits==1){
                        // If it's an NPC reply line addressing a hero, attribute to that hero without losing speaker context
                        if(line.trim().matches("^[\\p{L}][\\p{L}' -]{0,48}:\\s*[—–\"“-].*")){
                            passages.get(solo).append(line).append('\n');
                            continue;
                        }
                        speaker=solo;
                    }
                }
            }
            if(passages.containsKey(speaker))passages.get(speaker).append(line).append('\n');
        }
        Map<String,String> result=new LinkedHashMap<>();
        for(Map.Entry<String,StringBuilder> e:passages.entrySet())result.put(e.getKey(),e.getValue().toString());
        return result;
    }
    static boolean includesPerception(String input){
        for(String action:parse(input).values())if(DndActionCheckPolicy.activePerceptionSearch(action))return true;
        return false;
    }
}
