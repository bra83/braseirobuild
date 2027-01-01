package com.braseiro.dnd5e;

import java.util.*;
import java.util.regex.*;
import org.json.*;

final class SceneFrameBrief {
    private static final Pattern SPEECH=Pattern.compile("(?iu)(?:^|[.;!?]\\s*)\\s*(?:[—–-]\\s*)?[\\p{L}][\\p{L}' -]{0,45}:\\s*|[—–“\"«]|\\b(?:diz|pergunta|responde|comenta|sussurra|grita|murmura|disse|respondeu)\\b");
    private static final Pattern HIDDEN=Pattern.compile("\\b(?:pontos? de|foco|mana|pv|cd|teste|rolagem|pericia|inventario|d20|internamente|reserva de energia|pensa|decide|imagina|deseja|pretende|sabe que|sente que|planeja|nivel|bonus|modificador|espacos de magia|sabedoria|destreza|constituicao|percepcao|sobrevivencia|furtividade|intuicao)\\b");
    static String clip(String s,int limit){
        s=s.replaceAll("\\s+"," ").trim();
        if(s.length()<=limit)return s;
        int end=s.lastIndexOf(' ',limit);
        return end<1?"":s.substring(0,end).replaceFirst("(?iu)[,;:. ]*\\b(?:e|que|para|de|do|da|a|o|com|os|as|em|no|na|um|uma|se)$","").trim();
    }
    static String action(String scene){
        LinkedList<String> result=new LinkedList<>();
        Set<String> seen=new HashSet<>();
        for(String line:scene.split("[\\r\\n]+")){
            Matcher m=SPEECH.matcher(line);
            if(m.find())line=line.substring(0,m.start());
            for(String sentence:line.split("(?<=[.!?])\\s+")){
                String part=sentence.trim().replaceFirst("(?iu)^([\\p{L}'-]+),\\s*você\\s+","$1 ")
                    .replaceFirst("(?iu)\\s+(?:para (?:garantir|que|evitar|tentar)|a fim de|na esperança de)\\b.*$","")
                    .replaceFirst("(?iu),\\s+(?:distribuindo|confirmando|avaliando|tentando|observando|procurando)\\b.*$","")
                    .replaceFirst("[.,;:!? ]+$","");
                String key=SceneVisualPromptGuard.normalize(part);
                if(key.length()<9||HIDDEN.matcher(key).find()||key.matches("^(?:eu|vou|vamos|posso|quero|voce|voces)\\b.*"))continue;
                String shortText=clip(part,126);
                if(shortText.isEmpty()||!seen.add(SceneVisualPromptGuard.normalize(shortText)))continue;
                result.add(shortText);
                if(result.size()>3)result.removeFirst();
            }
        }
        StringBuilder joined=new StringBuilder();for(String x:result){if(joined.length()>0)joined.append(". ");joined.append(x);}return joined.toString();
    }
    static String build(String scene,String visual,JSONObject state,List<JSONObject> cast){
        String raw=scene==null?"":scene.trim();
        String focus=action(raw);
        if(raw.isEmpty())focus=action(visual==null?"":visual);
        if(raw.isEmpty()&&focus.isEmpty())return "";
        StringBuilder out=new StringBuilder("Fantasia cinematográfica 16:9, pintura digital sem texto ou interface. ");
        for(String k:new String[]{"location","time_of_day","weather"}){
            String value=clip(state.optString(k,""),55);
            if(!value.isEmpty())out.append(value).append(". ");
        }
        if(!focus.isEmpty())out.append(focus).append(". ");
        Set<String> used=new HashSet<>();
        String context=" "+SceneVisualPromptGuard.normalize(focus.isEmpty()?raw:focus)+" ";
        for(JSONObject figure:cast){
            String name=figure.optString("name","").trim(),key=SceneVisualPromptGuard.normalize(name);
            if(key.isEmpty()||!context.contains(" "+key+" ")||!used.add(key))continue;
            String desc=figure.optString("visual_description","").trim();
            if(desc.isEmpty()||SPEECH.matcher(desc).find()||HIDDEN.matcher(SceneVisualPromptGuard.normalize(desc)).find())
                desc=(figure.optString("species","")+" "+figure.optString("class_name","")).trim();
            desc=clip(desc,60);
            if(!desc.isEmpty()&&out.length()+name.length()+desc.length()<753)out.append(name).append(" (").append(desc).append("). ");
        }
        return out.append("Sem figurantes extras.").toString();
    }
}