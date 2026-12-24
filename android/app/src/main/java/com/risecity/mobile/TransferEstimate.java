package com.risecity.mobile;

import java.util.ArrayDeque;

/** A monotonic, windowed transfer estimator. It does not invent time before samples exist. */
final class TransferEstimate {
    private static final long WARMUP_MS=3000, WINDOW_MS=14000, STALE_MS=5000;
    private static final class Sample {
        final long time,bytes;
        Sample(long t,long b){time=t;bytes=b;}
    }
    private final ArrayDeque<Sample> history=new ArrayDeque<>();
    private long lastTime,lastBytes,lastSample,startedAt,lastProgress;
    private double average;
    TransferEstimate(long now,long initialBytes){
        lastTime=lastSample=startedAt=lastProgress=now;lastBytes=initialBytes;
        history.add(new Sample(now,initialBytes));
    }
    long update(long now,long bytes){
        if(now<lastTime||bytes<lastBytes){history.clear();history.add(new Sample(now,bytes));startedAt=lastSample=lastTime=lastProgress=now;lastBytes=bytes;average=0;return 0;}
        if(bytes>lastBytes){lastProgress=now;lastBytes=bytes;}lastTime=now;
        if(now-lastProgress>=STALE_MS){average=0;return 0;}
        if(now-lastSample<1000)return ready(now)?Math.round(average):0;
        lastSample=now;
        history.addLast(new Sample(now,bytes));
        while(history.size()>2&&now-history.peekFirst().time>WINDOW_MS)history.removeFirst();
        Sample first=history.peekFirst();long elapsed=Math.max(1,now-first.time),delta=Math.max(0,bytes-first.bytes);
        double measured=delta*1000.0/elapsed;
        average=average<=0?measured:average*.70+measured*.30;
        return ready(now)?Math.max(0,Math.round(average)):0;
    }
    private boolean ready(long now){return now-startedAt>=WARMUP_MS&&history.size()>=3&&average>0;}
}
