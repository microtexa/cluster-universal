package br.microtexa.cluster;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;
public class LogTest {
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("test-log").toFile();
  Journal j=new Journal(dir);
  for(int i=0;i<5000;i++)j.add("Consulta","Medida #"+i+" • tensão");
  ArrayBlockingQueue<File> files=new ArrayBlockingQueue<>(2);
  j.export("Primeiro",files::add);j.add("Bluetooth","reconexão");j.export("Segundo",files::add);j.close();
  String a=Files.readString(files.poll(12,TimeUnit.SECONDS).toPath());
  String b=Files.readString(files.poll(12,TimeUnit.SECONDS).toPath());
  assert a.contains("#0 • tensão")&&a.contains("#4999 • tensão")&&!a.contains("reconexão");
  assert b.contains("reconexão")&&b.split("Medida #").length==5001;
  System.out.println("5000 registros e duas exportações OK");
 }
}
