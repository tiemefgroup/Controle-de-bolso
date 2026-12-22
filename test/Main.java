package br.controle.bolso;
import java.io.*; import java.nio.file.*;
public class Main { public static void main(String[] a) throws Exception {
  final Adb[] d = {new Adb(Adb.loadKey(new File(a[0])))};
  Web w = new Web(18080, Files.readAllBytes(Paths.get("assets/index.html")), new Web.Sink(){
    public void state(byte[] m){ try{d[0].state(m);}catch(IOException e){System.out.println(e);} } public void phone(boolean o){System.out.println("fone "+o);} });
  d[0].run(15555, s->{System.out.println("estado "+s); w.status(s);}); } }
