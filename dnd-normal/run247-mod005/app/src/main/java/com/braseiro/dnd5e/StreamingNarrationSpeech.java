package com.braseiro.dnd5e;

import java.util.ArrayList;
import java.util.List;

/** A cumulative stream produces each completed sentence once. Never replay a revised prefix. */
final class StreamingNarrationSpeech {
    private String consumed="";
    private boolean invalid;
    boolean valid(){return !invalid;}
    List<String> drain(String text,boolean complete){
        List<String> out=new ArrayList<>();
        if(invalid||text==null)return out;
        if(!text.startsWith(consumed)){invalid=true;return out;}
        int start=consumed.length(),end=start;
        for(int i=start;i<text.length();i++){
            char c=text.charAt(i);
            if(c!='.'&&c!='!'&&c!='?'&&c!='…')continue;
            // A decimal or a split abbreviation must not be pronounced prematurely.
            int stop=i+1;
            while(stop<text.length()&&".!?…\"”’".indexOf(text.charAt(stop))>=0)stop++;
            if(stop==text.length()&&!complete)break;
            if(stop<text.length()&&!Character.isWhitespace(text.charAt(stop)))continue;
            if(c=='.'){
                int word=i;while(word>start&&Character.isLetter(text.charAt(word-1)))word--;
                String token=text.substring(word,i);
                if(token.length()==1||token.equalsIgnoreCase("Sr")||token.equalsIgnoreCase("Sra")||token.equalsIgnoreCase("Dr")||token.equalsIgnoreCase("Dra"))continue;
            }
            String sentence=text.substring(start,stop).trim();
            if(!sentence.isEmpty())out.add(sentence);
            end=stop;start=stop;i=stop-1;
        }
        if(complete&&start<text.length()){
            String tail=text.substring(start).trim();if(!tail.isEmpty())out.add(tail);end=text.length();
        }
        if(end>consumed.length())consumed=text.substring(0,end);
        return out;
    }
}
