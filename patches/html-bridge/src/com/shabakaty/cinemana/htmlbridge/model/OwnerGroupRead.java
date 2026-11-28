package com.shabakaty.cinemana.htmlbridge.model;

import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Bounded read-only collection metadata. No item traversal, image/path, mutations,
 * action handles or transport status. Native cursor and IDs stay in the owner.
 * Caller must serialize this on the existing process-owned read worker.
 */
public final class OwnerGroupRead {
    public static final int PAGE=24, LOOKAHEAD=25;
    public enum Status { OBSERVED, CHANGED, UNAVAILABLE }
    public interface Source {
        void checkOwnerWorker() throws Exception;
        List<NativeRow> page(Integer after) throws Exception;
    }
    public static final class NativeRow {
        final long id;
        final String name;
        public NativeRow(long id,String name){this.id=id;this.name=name;}
        boolean same(NativeRow other){return id==other.id&&name.equals(other.name);}
    }
    public static final class Row {
        public final String title,displayKey;
        private Row(String title,String key){this.title=title;displayKey=key;}
    }
    public static final class Page {
        public final Status status;
        public final List<Row> rows;
        public final boolean hasMore;
        final Integer nextNativeCursor;
        private Page(Status status,List<Row> rows,boolean more,Integer next){
            this.status=status;this.rows=Collections.unmodifiableList(new ArrayList<>(rows));
            hasMore=more;nextNativeCursor=next;
        }
    }
    private final Source source;
    private byte[] keySecret;
    public OwnerGroupRead(Source source){this.source=Objects.requireNonNull(source);}
    private synchronized Mac pageMac() throws Exception {
        if(keySecret==null){byte[] seed=new byte[32];new SecureRandom().nextBytes(seed);keySecret=seed;}
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(keySecret,"HmacSHA256"));return mac;
    }
    private static String key(Mac mac,long id){
        byte[] b=mac.doFinal(("group:"+id).getBytes(StandardCharsets.US_ASCII));
        char[] out=new char[64],digits="0123456789abcdef".toCharArray();
        for(int i=0;i<b.length;i++){int n=b[i]&255;out[2*i]=digits[n>>>4];out[2*i+1]=digits[n&15];}
        return new String(out);
    }
    private static Page empty(Status s){return new Page(s,Collections.emptyList(),false,null);}
    private static void interrupted() throws InterruptedException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
    }
    private static List<NativeRow> checked(List<NativeRow> source,Integer after){
        if(source==null||source.size()>LOOKAHEAD)throw new IllegalArgumentException("bounded group page");
        List<NativeRow> rows=new ArrayList<>(source);
        if(rows.size()>LOOKAHEAD)throw new IllegalArgumentException("bounded group page");
        long previous=after==null?0:after;
        for(NativeRow r:rows){
            if(r==null||r.id<=previous||r.id>Integer.MAX_VALUE||r.name==null||r.name.length()>320)
                throw new IllegalArgumentException("invalid group page");
            previous=r.id;
        }
        return rows;
    }
    public Page read(Integer after) throws Exception {
        if(after!=null&&after<=0)throw new IllegalArgumentException("native group cursor");
        source.checkOwnerWorker();
        interrupted();
        try{
            List<NativeRow> first=checked(source.page(after),after);
            interrupted();
            List<NativeRow> second=checked(source.page(after),after);
            if(first.size()!=second.size())return empty(Status.CHANGED);
            for(int i=0;i<first.size();i++)if(!first.get(i).same(second.get(i)))return empty(Status.CHANGED);
            interrupted();
            int n=Math.min(PAGE,first.size());List<Row> out=new ArrayList<>(n);
            if(n>0){
                Mac mac=pageMac();
                for(int i=0;i<n;i++){NativeRow r=first.get(i);out.add(new Row(OwnerPageRead.safeTitle(r.name),key(mac,r.id)));}
            }
            boolean more=first.size()>PAGE;
            return new Page(Status.OBSERVED,out,more,more?(int)first.get(n-1).id:null);
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw e;}
        catch(Exception e){return empty(Status.UNAVAILABLE);}
    }
}
