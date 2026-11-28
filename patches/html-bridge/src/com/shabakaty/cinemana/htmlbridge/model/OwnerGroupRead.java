package com.shabakaty.cinemana.htmlbridge.model;

import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Bounded read-only collection metadata. No item traversal, image/path, mutations,
 * transport status. Selection handles are ephemeral and separate from display keys;
 * their native bindings remain in the owner and are accepted only by the active session.
 * Caller must serialize this on the existing process-owned read worker.
 */
public final class OwnerGroupRead {
    public static final int PAGE=24, LOOKAHEAD=25;
    // The exact legacy name witness stays in the owner. Cap each SQLite BLOB
    // result at 4 KiB, at most 25 per snapshot; display remains 160 characters.
    static final int MAX_NAME_BYTES=4096;
    public enum Status { OBSERVED, CHANGED, UNAVAILABLE }
    public interface Source {
        void checkOwnerWorker() throws Exception;
        List<NativeRow> page(Integer after) throws Exception;
    }
    public static final class NativeRow {
        final long id;
        final String name;
        final boolean selectable;
        private final byte[] exactName;
        public NativeRow(long id,String name){this(id,name,true);}
        public NativeRow(long id,String name,boolean selectable){
            this(id,name,selectable&&name!=null?name.getBytes(StandardCharsets.UTF_8):null);
        }
        NativeRow(long id,String prefix,byte[] witness){
            if(witness!=null&&witness.length>MAX_NAME_BYTES)throw new IllegalArgumentException("group name witness limit");
            this.id=id;name=prefix;selectable=witness!=null;exactName=witness==null?null:witness.clone();
        }
        boolean same(NativeRow other){
            return other!=null&&id==other.id&&Objects.equals(name,other.name)&&Arrays.equals(exactName,other.exactName);
        }
    }
    public static final class Row {
        public final String title,displayKey;
        /** Page-scoped, single selection only; never use displayKey as authority. Empty if exact group identity cannot be bounded. */
        public final String selectionHandle;
        private Row(String title,String key,String handle){this.title=title;displayKey=key;selectionHandle=handle;}
    }
    public static final class Page {
        public final Status status;
        public final List<Row> rows;
        public final boolean hasMore;
        final Integer nextNativeCursor;
        final Map<String,NativeRow> selections; // never serialize native rows
        private Page(Status status,List<Row> rows,boolean more,Integer next,Map<String,NativeRow> selections){
            this.status=status;this.rows=Collections.unmodifiableList(new ArrayList<>(rows));
            hasMore=more;nextNativeCursor=next;
            this.selections=Collections.unmodifiableMap(new HashMap<>(selections));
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
    private static String key(Mac mac,String domain){
        byte[] b=mac.doFinal(domain.getBytes(StandardCharsets.US_ASCII));
        char[] out=new char[64],digits="0123456789abcdef".toCharArray();
        for(int i=0;i<b.length;i++){int n=b[i]&255;out[2*i]=digits[n>>>4];out[2*i+1]=digits[n&15];}
        return new String(out);
    }
    private static Page empty(Status s){return new Page(s,Collections.emptyList(),false,null,Collections.emptyMap());}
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
            Map<String,NativeRow> selections=new HashMap<>();
            if(n>0){
                Mac mac=pageMac();
                // A new nonce on each observed page; no handle reuse even across
                // identical REFRESH/FIRST results, generations or owner instances.
                String nonce=UUID.randomUUID().toString();
                for(int i=0;i<n;i++){
                    NativeRow r=first.get(i);
                    String handle=r.selectable?"m:"+key(mac,"member:"+nonce+":"+r.id):"";
                    if(r.selectable&&selections.put(handle,r)!=null)throw new IllegalStateException("selection collision");
                    out.add(new Row(OwnerPageRead.safeTitle(r.name),key(mac,"group:"+r.id),handle));
                }
            }
            boolean more=first.size()>PAGE;
            return new Page(Status.OBSERVED,out,more,more?(int)first.get(n-1).id:null,selections);
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw e;}
        catch(Exception e){return empty(Status.UNAVAILABLE);}
    }
}
