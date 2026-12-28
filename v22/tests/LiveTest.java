package br.microtexa.cluster;
import java.util.*;
public class LiveTest implements LiveLink.Bus {
 final List<String> trace=new ArrayList<>();
 String trigger="010D",proto="A5",head="83F17A7F01117F";
 boolean physical,positive;
 public boolean active(){return true;}
 public void report(String event){}
 public String query(String q){
  trace.add(q);
  if(q.equals("ATDPN"))return proto;
  if(q.equals("ATDP"))return "ISO 14230-4";
  if(q.equals("ATSH817AF1")){physical=true;return "OK";}
  if(q.equals("2180"))return "6180AABB";
  if(physical||positive){
   if(q.equals("010C"))return "410C0C80";
   if(q.equals("010D"))return "410D00";
   if(q.equals("0100"))return "4100FFFFFFFF";
  }
  if(q.equals(trigger))return "SEARCHING...\r7F0111";
  return "SEARCHING...\rUNABLE TO CONNECT";
 }
 public String headers(String q){trace.add("headers "+q);return q.equals("2180")?"84F17A6180AABB":head;}
 public static void main(String[] a){
  for(String cmd:new String[]{"0100","010C","010D"}){
   LiveTest bus=new LiveTest();bus.trigger=cmd;
   LiveLink x=new LiveLink();assert x.probe(bus):bus.trace;
   assert x.confirmed&&x.rpm&&x.speed&&x.source.equals("7A");
   assert bus.trace.get(bus.trace.indexOf(cmd)+1).equals("ATDPN");
   assert bus.trace.contains("headers "+cmd)&&!bus.trace.contains("ATWS");
  }
  LiveTest b=new LiveTest();b.proto="0";LiveLink link=new LiveLink();
  assert !link.probe(b)&&link.contact&&!b.physical;
  b=new LiveTest();b.head="83F17A7F0111FF";assert !new LiveLink().probe(b)&&!b.physical;
  assert LiveLink.sender("83F17A7F0111\r83F1107F0111","7F0111").isEmpty();
  b=new LiveTest();b.positive=true;assert new LiveLink().probe(b)&&b.trace.size()==3;
  System.out.println("OK • 010D após duas falhas, protocolo, identificação, quadro inválido e leituras sintéticas");
 }
}
