package br.microtexa.cluster;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class ChannelTest implements ElmChannel.Port {
 final ElmChannel channel=new ElmChannel();
 final BlockingQueue<String> sent=new LinkedBlockingQueue<>();
 final ExecutorService executor=Executors.newSingleThreadExecutor();
 final AtomicInteger gen=new AtomicInteger(1);
 public boolean alive(int g){return g==gen.get();}
 public boolean write(String q,int g){sent.add(q);return true;}
 public void trace(String event){}
 void rx(String s){channel.feed(s,gen.get(),this);}
 Future<String> start(String q,int timeout)throws Exception{
  Future<String> f=executor.submit(()->channel.exchange(q,gen.get(),timeout,this,false));
  if(!q.equals(sent.poll(2,TimeUnit.SECONDS)))throw new AssertionError(q);
  return f;
 }
 void test()throws Exception{
  Future<String> f=start("ATFI",4000);
  rx("BUS INIT: ");Thread.sleep(450);
  assert !f.isDone();
  rx("OK\r\r>");assert f.get().equals("BUS INIT: OK");
  f=start("010C",4000);rx("7F0111\r");Thread.sleep(400);assert !f.isDone();rx("\r>");
  assert f.get().equals("7F0111");
  f=start("0100",4000);rx("SEARCHING...\r");rx("UNABLE TO CONNECT\r\r>");
  assert f.get().contains("UNABLE TO CONNECT");
  f=start("ATI",2000);rx("7F0111\r\r>");assert f.get().isEmpty();
  f=start("010C",2000);rx("410D22>");assert f.get().isEmpty();
  f=start("010C",100);rx("410C");assert f.get().isEmpty();
  assert channel.blocked(1);
  assert channel.exchange("ATI",1,100,this,false).isEmpty()&&sent.isEmpty();
  rx("0C80\r>");assert !channel.blocked(1);
  f=start("ATRV",2000);rx("11.");rx("64V\r>");assert f.get().equals("11.64V");
  f=start("ATSI",100);assert f.get().isEmpty();gen.incrementAndGet();
  assert !channel.blocked(2);
  f=start("ATI",2000);rx("ELM327 v1.4b\r>");assert f.get().contains("ELM327");
  assert ElmChannel.source7A("84 F1 7A 61 80 12 34").equals("61801234");
  assert ElmChannel.source7A("84 F1 26 61 80 12 34").isEmpty();
  assert ElmChannel.source7A("84 F1 7A 61 80 12 34 FF").isEmpty();
  assert ElmChannel.frame("0100","7F2111").isEmpty();
  System.out.println("OK • prompt, atraso, fragmentos, negativos, origem e reconexão");
 }
 public static void main(String[] a)throws Exception{
  ChannelTest t=new ChannelTest();try{t.test();}finally{t.executor.shutdownNow();}
 }
}
