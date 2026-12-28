package br.microtexa.cluster;
import java.util.*;

// Local, read-only Mode 01 decoder. One instance per session. Input ends before '>'.
public final class LocalObd {
 private String source="";
 private final boolean[] available=new boolean[97];
 private final boolean[] known=new boolean[3];
 public String source(){return source;}
 private static int hex(String h,int start){return Integer.parseInt(h.substring(start,start+2),16);}
 static int bytes(int pid){
  switch(pid){
   case 0:case 32:case 64:case 1:return 4;
   case 12:case 16:case 31:case 66:case 94:return 2;
   case 4:case 5:case 13:case 15:case 17:case 47:return 1;
   default:return -1;
  }
 }
 public String decode(String q,String raw){
  if(raw==null||!q.matches("01[0-9A-F]{2}"))return "";
  int pid=hex(q,2),len=bytes(pid);
  if(len<0)return "";
  String match="",who="";
  for(String row:raw.split("[\\r\\n]+")){
   String h=row.toUpperCase(Locale.US).replaceAll("\\s+","").replaceFirst("^SEARCHING\\.\\.\\.","");
   if(h.length()<11||!h.matches("[A-F0-9]+"))continue;
   String id,body;
   if(h.matches("7E[89A-F](?:[0-9A-F]{2}){4,8}")){
    int n=hex(h,3);
    if(n<3||n>7||h.length()<5+2*n)continue;
    id=h.substring(0,3);body=h.substring(5,5+2*n);
   }else{
    if(h.length()%2!=0)continue;
    int pos=6,n;
    if(h.startsWith("486B")){
     n=h.startsWith("7F",6)?3:len+2;
    }else if((hex(h,0)&192)==128&&h.startsWith("F1",2)){
     n=hex(h,0)&63;if(n==0){n=hex(h,6);pos=8;}
    }else continue;
    int end=pos+2*n;
    if(h.length()==end+2){
     int sum=0;for(int i=0;i<end;i+=2)sum+=hex(h,i);
     if((sum&255)!=hex(h,end))continue;
    }else if(h.length()!=end)continue;
    id=h.substring(2,6);body=h.substring(pos,end);
   }
   if(!source.isEmpty()&&!id.equals(source))continue;
   if(!(body.startsWith("41"+q.substring(2))&&body.length()==4+2*len)&&!body.matches("7F01.."))continue;
   if(!who.isEmpty()&&(!who.equals(id)||!body.equals(match)))return "";
   who=id;match=body;
  }
  if(match.startsWith("41")){
   source=who;
   if(pid%32==0){
    long bits=Long.parseLong(match.substring(4),16);
    known[pid/32]=true;
    for(int k=1;k<=32;k++)available[pid+k]=(bits&(1L<<(32-k)))!=0;
   }else available[pid]=true;
  }
  return match;
 }
 public boolean supported(int pid){return pid>0&&pid<=96&&available[pid];}
 public boolean possible(int pid){
  return supported(pid)||(pid>0&&pid<=96&&!known[(pid-1)/32]&&(pid<=32||possible(((pid-1)/32)*32)));
 }
 public String[] schedule(){
  ArrayList<String> items=new ArrayList<>();
  for(int pid:new int[]{12,13,17,66,12,13,5,47,4,15,1,31,94,16})
   if(supported(pid))items.add(String.format(Locale.US,"01%02X",pid));
  return items.toArray(new String[0]);
 }
}
