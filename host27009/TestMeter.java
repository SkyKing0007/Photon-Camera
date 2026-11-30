public class TestMeter {
private static boolean iris27009MeterTimestampEligible(long rawTs, long previewTs,
            boolean exactOwner, boolean allowRecentPairedPhoto) {
        if (rawTs <= 0L || previewTs <= 0L || rawTs > previewTs) return false;
        long age = previewTs - rawTs;
        return age <= 333_000_000L && (!exactOwner || age == 0L ||
                (allowRecentPairedPhoto && age <= 150_000_000L));
    }
 public static void main(String[] a){int n=0;long t=1_000_000_000L;for(boolean exact:new boolean[]{false,true})for(boolean recent:new boolean[]{false,true})for(long age:new long[]{-1,0,1,149999999,150000000,150000001,332999999,333000000,333000001,1000000000,1000000001}){boolean expected=age>=0&&age<=333000000&&(!exact||age==0||recent&&age<=150000000);if(iris27009MeterTimestampEligible(t-age,t,exact,recent)!=expected)throw new AssertionError();n++;}System.out.println("PASS actual timestamp eligibility "+n+" cases; old live/Night window preserved; shutter only <=150ms; no future/invalid");}}