package br.microtexa.cluster;

// Retain the transport that actually returned a vehicle frame, including a negative reply.
final class LiveLink {
 interface Bus {
  String query(String command);
  String headers(String command);
  boolean active();
  void report(String event);
 }
 String protocol="",source="",ident="",trigger="",negative="";
 boolean speed,rpm,confirmed,contact;
 boolean probe(Bus bus){
  for(String q:new String[]{"0100","010C","010D"}){
   if(!bus.active())return false;
   String value=ElmChannel.frame(q,bus.query(q));
   if(value.isEmpty())continue;
   contact=true;
   if(value.startsWith("7F")){
    negative=value;trigger=q;
    if(!rpm&&!speed)identify(bus);
    break;
   }
   if(q.equals("010C"))rpm=true;
   if(q.equals("010D"))speed=true;
  }
  return speed||rpm;
 }
 void identify(Bus bus){
  if(!bus.active())return;
  protocol=ElmChannel.payload("ATDPN",bus.query("ATDPN"));
  String desc=bus.query("ATDP");
  bus.report("Resposta "+negative+" em "+trigger+" • protocolo "+protocol+" "+desc);
  if(!bus.active())return;
  String raw=bus.headers(trigger);
  bus.report("Origem "+trigger+" • "+raw);
  if(!protocol.matches("A?[45]")||!bus.active())return;
  source=sender(raw,negative);
  if(source.isEmpty())return;
  bus.report("KWP • endereço que respondeu "+source);
  if(!ok(bus,"ATSH81"+source+"F1"))return;
  bus.query("ATAL");
  if(!bus.active())return;
  // Read identification first. Start a Renault session only at the original injection candidate.
  ident=ElmChannel.frame("2180",bus.query("2180"));
  if(!validId(ident)&&source.equals("7A")&&bus.active()){
   String ack=bus.query("10C0");
   if(ElmChannel.frame("10C0",ack).startsWith("50C0")&&bus.active())
    ident=ElmChannel.frame("2180",bus.query("2180"));
  }
  if(validId(ident)&&bus.active())confirmed=source.equals(sender(bus.headers("2180"),ident));
  bus.report("KWP "+source+" • identificação "+(confirmed?"confirmada":"pendente"));
  if(!bus.active())return;
  rpm=ElmChannel.frame("010C",bus.query("010C")).startsWith("410C");
  if(bus.active())speed=ElmChannel.frame("010D",bus.query("010D")).startsWith("410D");
 }
 static boolean validId(String s){return s.startsWith("6180")&&s.length()>=8;}
 static boolean ok(Bus bus,String cmd){return bus.active()&&ElmChannel.payload(cmd,bus.query(cmd)).equals("OK");}
 static String sender(String rows,String expected){
  String addr="";
  for(String line:rows.split("[\\r\\n]+")){
   String h=ElmChannel.compact(line).replace("SEARCHING...","");
   if(!h.matches("[89AB][0-9A-F]F1[0-9A-F]{2}(?:[0-9A-F]{2}){3,}"))continue;
   int size=Integer.parseInt(h.substring(0,2),16)&63,pos=6;
   if(size==0){size=Integer.parseInt(h.substring(6,8),16);pos=8;}
   int end=pos+2*size;
   if(size<3||size*2!=expected.length()||(h.length()!=end&&h.length()!=end+2))continue;
   if(!expected.equals(h.substring(pos,end)))continue;
   if(h.length()==end+2){
    int sum=0;
    for(int i=0;i<end;i+=2)sum+=Integer.parseInt(h.substring(i,i+2),16);
    if((sum&255)!=Integer.parseInt(h.substring(end),16))continue;
   }
   String a=h.substring(4,6);
   if(a.equals("00")||a.equals("FF")||a.equals("F1")||a.equals("33")||(!addr.isEmpty()&&!addr.equals(a)))return "";
   addr=a;
  }
  return addr;
 }
}
