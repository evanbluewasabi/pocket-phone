package dev.pocket;

import java.util.ArrayDeque;

/** Keep the existing high-tier wire budget, including worst modeled overhead.
 * The very small window is owned by Video's existing serialized state. */
final class CallWireBudget {
    static final int MAX_BYTES=495_000, MAX_PACKETS=445, OVERHEAD=100;
    private record Burst(long at,int bytes,int packets){}
    private final ArrayDeque<Burst> sent=new ArrayDeque<>();
    private int bytes,packets;
    private void trim(long now){
        while(!sent.isEmpty()&&now-sent.peek().at>=1_000_000_000L){
            var b=sent.remove();bytes-=b.bytes;packets-=b.packets;
        }
    }
    boolean take(long now,int payload,int parts,int limit){
        trim(now);
        int total=payload+parts*OVERHEAD;
        if(parts<=0||parts>40||payload<=0||payload>42000||
           bytes+total>Math.min(MAX_BYTES,limit)||packets+parts>MAX_PACKETS)return false;
        int burstBytes=total,burstParts=parts;
        var recent=sent.descendingIterator();
        while(recent.hasNext()){
            var b=recent.next();
            if(now-b.at>=100_000_000L)break;
            burstBytes+=b.bytes;burstParts+=b.packets;
        }
        // A keyframe plus its nearby pictures may burst, but not an
        // unlimited run of keyframes after a loss or scene change.
        if(burstBytes>90_000||burstParts>80)return false;
        sent.add(new Burst(now,total,parts));bytes+=total;packets+=parts;
        return true;
    }
    void clear(){sent.clear();bytes=packets=0;}
}