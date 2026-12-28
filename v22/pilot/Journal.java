package br.microtexa.cluster;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

final class Journal {
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private final SimpleDateFormat clock=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z",Locale.US);
 private final File history;
 private boolean missed;
 Journal(File dir){
  history=new File(dir,"cluster-"+UUID.randomUUID()+".log");
  io.execute(()->{
   dir.mkdirs();
   File[] files=dir.listFiles();
   if(files!=null)for(File f:files)if(f.getName().endsWith(".log")||f.lastModified()<System.currentTimeMillis()-86400000L)f.delete();
  });
  add("APP","Início do registro");
 }
 void add(String source,String text){
  long when=System.currentTimeMillis();
  io.execute(()->{
   try(FileOutputStream out=new FileOutputStream(history,true)){
    write(out,clock.format(new Date(when))+"  ["+source+"]  "+text+"\n");
   }catch(IOException e){missed=true;}
  });
 }
 static void write(OutputStream out,String text)throws IOException{out.write(text.getBytes(StandardCharsets.UTF_8));}
 static void copy(File f,OutputStream out)throws IOException{
  try(InputStream in=new FileInputStream(f)){
   byte[] buf=new byte[32768];int n;
   while((n=in.read(buf))!=-1)out.write(buf,0,n);
  }
 }
 interface Callback{void ready(File file);}
 void export(String summary,Callback cb){
  Date cutoff=new Date();
  io.execute(()->{
   String stamp=new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(cutoff);
   File file=new File(history.getParentFile(),"Cluster-"+stamp+"-"+UUID.randomUUID()+".txt");
   try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
    write(out,"CLUSTER UNIVERSAL 22  •  RELATÓRIO DE DIAGNÓSTICO\n"+clock.format(cutoff)+"\n"+summary+
     "\n\nHISTÓRICO DESTA EXECUÇÃO\n"+(missed?"ATENÇÃO • falha de gravação, histórico incompleto\n":""));
    copy(history,out);
   }catch(IOException e){file.delete();cb.ready(null);return;}
   cb.ready(file);
  });
 }
 void close(){io.shutdown();}
}
