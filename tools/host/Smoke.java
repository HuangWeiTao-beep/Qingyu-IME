package org.qingyu.ime;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.*;
import java.util.Arrays;

class Rime {
    static native boolean open(String src,String data,boolean deploy);
    static native void close();
    static native boolean reset(boolean active, boolean nine);
    static native byte[][] step(int code,int index,int limit,int caret);
    static byte[][] step(int code,int index,int limit){return step(code,index,limit,-1);}
}
class Asr {
    static native boolean load(String model,String vad,boolean english);
    static native byte[] push(short[] pcm);
    static native void free();
}
public class Smoke {
    static String text(byte[] s){return s==null?"":new String(s,StandardCharsets.UTF_8);}
    public static void main(String[] args)throws Exception{
        System.loadLibrary("qingyu");
        for(int round=0;round<2;round++){
            if(!Rime.open(args[0],args[1],false) || !Rime.reset(true,false))throw new AssertionError("session");
            for(String[] item:new String[][]{{"nihao","你好"},{"shurufa","输入法"},{"wusongpinyin","雾凇拼音"},{"woaini","我爱你"}}){
                for(char c:item[0].toCharArray())Rime.step(c,0,10);
                byte[][] words=Rime.step(-3,0,80);
                if(!item[1].equals(text(words[4])))throw new AssertionError(item[0]);
                if(!item[1].equals(text(Rime.step(-1,0,10)[0])))throw new AssertionError("commit");
            }
            Rime.step('n',0,10);
            Rime.step('i',0,10);
            if(!text(Rime.step(0xff08,0,10)[1]).equals("n"))throw new AssertionError("delete");
            Rime.reset(false,false); Rime.reset(true,false);
            if(!text(Rime.step(-3,0,10)[1]).isEmpty())throw new AssertionError("old input");
            Rime.close();System.out.println("Rime round "+round+" passed");
        }
        System.loadLibrary("dictate");
        if(Asr.load(args[2]+"/missing","missing",false))throw new AssertionError("missing file accepted");
        for(String lang:new String[]{"zh","en"}){
            String path=args[2]+"/";
            boolean en=lang.equals("en");
            if(!Asr.load(path+(en?"en-ru-uk":"zh")+".tzf",path+"silero_vad.onnx",en))throw new AssertionError("model");
            ShortBuffer b=ByteBuffer.wrap(Files.readAllBytes(Paths.get(path+lang+".s16"))).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            StringBuilder events=new StringBuilder();
            while(b.hasRemaining()){
                short[] a=new short[Math.min(b.remaining(),1600)];
                b.get(a);events.append(text(Asr.push(a)));
            }
            events.append(text(Asr.push(null)));
            if(events.indexOf("\"commit\"")<0)throw new AssertionError("no result");
            Asr.free();System.out.println("TinyASR "+lang+" produced committed words");
        }
    }
}
