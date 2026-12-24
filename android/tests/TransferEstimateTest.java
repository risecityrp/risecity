package com.risecity.mobile;
public final class TransferEstimateTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        TransferEstimate e=new TransferEstimate(100,8000000);
        check(e.update(1100,10000000)==0,"warmup 1");
        check(e.update(2100,12000000)==0,"warmup 2");
        long stable=e.update(3100,14000000);check(stable>=1900000&&stable<=2100000,"stable 2 MB/s: "+stable);
        long after=e.update(4100,14300000);check(after>1000000&&after<2100000,"smooth short speed drop: "+after);
        check(e.update(9600,14300000)==0,"stale transfer");
        check(e.update(9700,0)==0,"restart resets estimate");
        System.out.println("Transfer estimate tests passed");
    }
}
