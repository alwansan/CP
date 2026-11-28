package com.shabakaty.cinemana.htmlbridge.model;

import java.util.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerGroupRead.*;

public final class OwnerGroupReadTest {
    private static int assertions;
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
    private static final class Fixture implements Source {
        final List<NativeRow> rows=new ArrayList<>();
        int checks,calls;boolean wrongOwner,fail,oversize,drift,unordered;
        @Override public void checkOwnerWorker(){checks++;if(wrongOwner)throw new IllegalStateException("owner");}
        @Override public List<NativeRow> page(Integer after)throws Exception{
            calls++;
            if(fail)throw new java.io.IOException("unavailable");
            List<NativeRow> out=new ArrayList<>();
            for(NativeRow r:rows)if(after==null||r.id>after){out.add(r);if(!oversize&&out.size()==25)break;}
            if(drift&&calls%2==0&&!out.isEmpty())out.set(0,new NativeRow(out.get(0).id,"renamed"));
            if(unordered&&out.size()>1)Collections.swap(out,0,1);
            return out;
        }
        void seed(int n){rows.clear();for(int i=1;i<=n;i++)rows.add(new NativeRow(i,"CP group "+i));}
    }
    private static void empty(Page p,Status s){check(p.status==s,"status");check(p.rows.isEmpty()&&!p.hasMore&&p.nextNativeCursor==null,"no partial data");}
    public static void main(String[] args)throws Exception{
        Fixture f=new Fixture();OwnerGroupRead reader=new OwnerGroupRead(f);
        empty(reader.read(null),Status.OBSERVED);
        f.seed(53);f.rows.set(1,new NativeRow(2,"CP group 1"));
        Page a=reader.read(null),b=reader.read(a.nextNativeCursor),c=reader.read(b.nextNativeCursor);
        check(a.status==Status.OBSERVED&&a.rows.size()==24&&a.hasMore&&a.nextNativeCursor==24,"first page");
        check(b.status==Status.OBSERVED&&b.rows.size()==24&&b.hasMore&&b.nextNativeCursor==48,"second page");
        check(c.status==Status.OBSERVED&&c.rows.size()==5&&!c.hasMore&&c.nextNativeCursor==null,"last page");
        Set<String> keys=new HashSet<>();for(Page p:Arrays.asList(a,b,c))for(Row r:p.rows){
            check(r.displayKey.matches("[0-9a-f]{64}")&&keys.add(r.displayKey),"unique opaque group key");}
        check(a.rows.get(0).title.equals(a.rows.get(1).title),"duplicate display names valid");
        Page again=reader.read(null);check(again.rows.get(0).displayKey.equals(a.rows.get(0).displayKey),"stable key");
        f.rows.set(0,new NativeRow(1,"New name"));Page renamed=reader.read(null);
        check(renamed.rows.get(0).title.equals("New name")&&renamed.rows.get(0).displayKey.equals(a.rows.get(0).displayKey),"rename stable identity");
        check(!new OwnerGroupRead(f).read(null).rows.get(0).displayKey.equals(a.rows.get(0).displayKey),"reader-local key");
        empty(reader.read(53),Status.OBSERVED);
        boolean rejected=false;int calls=f.calls;try{reader.read(0);}catch(IllegalArgumentException e){rejected=true;}check(rejected&&f.calls==calls,"invalid cursor rejected before reads");
        f.wrongOwner=true;rejected=false;try{reader.read(null);}catch(IllegalStateException e){rejected=true;}check(rejected&&f.calls==calls,"wrong owner no reads");f.wrongOwner=false;
        f.fail=true;empty(reader.read(null),Status.UNAVAILABLE);f.fail=false;
        f.oversize=true;empty(reader.read(null),Status.UNAVAILABLE);f.oversize=false;
        f.unordered=true;empty(reader.read(null),Status.UNAVAILABLE);f.unordered=false;
        f.calls=0;f.drift=true;empty(reader.read(null),Status.CHANGED);f.drift=false;
        f.rows.clear();f.rows.add(new NativeRow(0,"invalid"));empty(reader.read(null),Status.UNAVAILABLE);
        f.rows.set(0,new NativeRow((long)Integer.MAX_VALUE+1,"invalid"));empty(reader.read(null),Status.UNAVAILABLE);
        f.rows.set(0,new NativeRow(1,null));empty(reader.read(null),Status.UNAVAILABLE);
        f.rows.set(0,new NativeRow(1,"A\u202eB"));check(reader.read(null).rows.get(0).title.equals("AB"),"safe title");
        f.rows.add(new NativeRow(1,"duplicate"));empty(reader.read(null),Status.UNAVAILABLE);
        byte[] witness=new byte[OwnerGroupRead.MAX_NAME_BYTES];Arrays.fill(witness,(byte)'x');
        NativeRow longA=new NativeRow(1,"same visible prefix",witness);
        witness[witness.length-1]='y';
        NativeRow longB=new NativeRow(1,"same visible prefix",witness);
        check(!longA.same(longB),"exact long suffix change");
        f.rows.clear();f.rows.add(longA);Page longPage=reader.read(null);
        check(longPage.rows.size()==1&&!longPage.rows.get(0).selectionHandle.isEmpty(),"bounded long name selectable");
        f.rows.set(0,new NativeRow(1,"same visible prefix",(byte[])null));Page oversized=reader.read(null);
        check(oversized.rows.size()==1&&oversized.rows.get(0).selectionHandle.isEmpty(),"oversize visible but no authority");
        boolean tooLarge=false;try{new NativeRow(1,"prefix",new byte[OwnerGroupRead.MAX_NAME_BYTES+1]);}catch(IllegalArgumentException e){tooLarge=true;}
        check(tooLarge,"witness limit");
        f.seed(24);Page exact=reader.read(null);check(exact.rows.size()==24&&!exact.hasMore,"exact page boundary");
        f.seed(25);Page lookahead=reader.read(null);check(lookahead.rows.size()==24&&lookahead.hasMore,"lookahead boundary");
        check(reader.read(lookahead.nextNativeCursor).rows.size()==1,"one row tail");
        try{a.rows.clear();throw new AssertionError("mutable view");}catch(UnsupportedOperationException expected){assertions++;}
        Thread.currentThread().interrupt();rejected=false;try{reader.read(null);}catch(InterruptedException e){rejected=true;}finally{Thread.interrupted();}
        check(rejected,"interrupt not converted into success");
        System.out.println("CP_OWNER_GROUP_READ_PASS assertions="+assertions+" rows=53 page=24 native_cursor=private");
    }
}
