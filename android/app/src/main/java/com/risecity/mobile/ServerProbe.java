package com.risecity.mobile;
import java.net.*;
import java.nio.charset.StandardCharsets;
final class ServerProbe {
    static final class Result {
        final boolean answered;final int players,maxPlayers,latency;
        Result(boolean a,int p,int m,int l){answered=a;players=p;maxPlayers=m;latency=l;}
    }
    static Result query(){
        try(DatagramSocket socket=new DatagramSocket()){
            socket.setSoTimeout(1800);
            InetAddress ip=InetAddress.getByName(Config.HOST);
            byte[] addr=ip.getAddress();if(addr.length!=4)throw new IllegalStateException();
            byte[] q={'S','A','M','P',addr[0],addr[1],addr[2],addr[3],(byte)(Config.PORT&255),(byte)((Config.PORT>>>8)&255),'i'};
            socket.connect(ip,Config.PORT);
            long start=System.nanoTime();
            socket.send(new DatagramPacket(q,q.length));
            byte[] reply=new byte[4096];DatagramPacket packet=new DatagramPacket(reply,reply.length);
            socket.receive(packet);
            if(packet.getLength()<16)throw new IllegalStateException();
            for(int i=0;i<11;i++)if(reply[i]!=q[i])throw new IllegalStateException();
            int p=(reply[12]&255)|((reply[13]&255)<<8),m=(reply[14]&255)|((reply[15]&255)<<8);
            if(m<p||m==0)throw new IllegalStateException();
            return new Result(true,p,m,(int)((System.nanoTime()-start)/1_000_000L));
        }catch(Exception e){return new Result(false,0,0,0);}
    }
}
