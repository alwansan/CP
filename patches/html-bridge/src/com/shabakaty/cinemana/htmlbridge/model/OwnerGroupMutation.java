package com.shabakaty.cinemana.htmlbridge.model;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Owner-only two-step group action. The session resolves a current page
 * selection, schedules both phases on its existing worker, and consumes a
 * single confirmation before enqueue. No native IDs or snapshots leave it.
 * An ambiguous release must poison that process session, not trigger retry.
 */
public final class OwnerGroupMutation {
    public static final int MAX_MEMBERS=64, MAX_IMAGE_BYTES=4096;
    public enum Action { RENAME, DELETE }
    public enum Status { PREPARED, COMMITTED, INVALID, STALE, UNSUPPORTED, UNAVAILABLE, ROLLED_BACK, UNKNOWN }
    public interface Source { Transaction begin() throws Exception; }
    public interface Transaction {
        Snapshot snapshot(int id)throws Exception;
        int rename(Snapshot before,String name)throws Exception;
        int unassign(int id)throws Exception;
        int delete(int id)throws Exception;
        boolean unassigned(Snapshot before)throws Exception;
        void markSuccessful()throws Exception;
        void end()throws Exception;
    }
    public static final class UnsupportedWitness extends Exception {
        public UnsupportedWitness(){super("group action requires legacy fallback");}
    }
    static final class Member {
        final String id; final int task;
        Member(String id,int task)throws UnsupportedWitness{
            if(id==null||!id.matches("[A-Za-z0-9_.:-]{1,128}"))throw new UnsupportedWitness();
            this.id=id;this.task=task;
        }
        @Override public boolean equals(Object x){return x instanceof Member&&id.equals(((Member)x).id)&&task==((Member)x).task;}
        @Override public int hashCode(){return 31*id.hashCode()+task;}
    }
    public static final class Snapshot {
        final OwnerGroupRead.NativeRow group;
        final String image;
        final List<Member> members;
        Snapshot(OwnerGroupRead.NativeRow group,String image,List<Member> members)throws UnsupportedWitness{
            // Existing names must be shown exactly in confirmation; never authorize
            // a destructive operation using a truncated/sanitized display name.
            if(group==null||group.id<=0||group.id>Integer.MAX_VALUE||!group.selectable||
                !OwnerGroupCreate.validName(group.name)||
                !group.same(new OwnerGroupRead.NativeRow(group.id,group.name))||
                image==null||image.getBytes(StandardCharsets.UTF_8).length>MAX_IMAGE_BYTES||
                !new String(image.getBytes(StandardCharsets.UTF_8),StandardCharsets.UTF_8).equals(image)||
                members==null||members.size()>MAX_MEMBERS)throw new UnsupportedWitness();
            ArrayList<Member> copy=new ArrayList<>(members);
            String previous=null;
            for(Member m:copy){
                if(m==null||(previous!=null&&previous.compareTo(m.id)>=0))throw new UnsupportedWitness();
                previous=m.id;
            }
            this.group=group;this.image=image;this.members=Collections.unmodifiableList(copy);
        }
        boolean same(Snapshot other){return other!=null&&group.same(other.group)&&image.equals(other.image)&&members.equals(other.members);}
        Snapshot renamed(String name)throws UnsupportedWitness{return new Snapshot(new OwnerGroupRead.NativeRow(group.id,name),image,members);}
    }
    static final class Prepared {
        final Snapshot snapshot;
        final Action action;
        final String newName,token;
        private Prepared(Snapshot snapshot,Action action,String newName){
            this.snapshot=snapshot;this.action=action;this.newName=newName;
            token="g:"+UUID.randomUUID().toString();
        }
    }
    static final class Preparation {
        final Status status;final Prepared prepared;
        private Preparation(Status s,Prepared p){status=s;prepared=p;}
    }
    private final Source source;
    public OwnerGroupMutation(Source source){this.source=Objects.requireNonNull(source);}
    static boolean valid(Action action,String name){
        return action==Action.RENAME?OwnerGroupCreate.validName(name):action==Action.DELETE&&name==null;
    }
    public static boolean tokenShape(String token){return token!=null&&token.matches("g:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
    private static Preparation result(Status s){return new Preparation(s,null);}
    private static void checkInterrupted()throws InterruptedException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
    }
    Preparation prepare(OwnerGroupRead.NativeRow selected,Action action,String name){
        if(selected==null||!selected.selectable||selected.id<=0||selected.id>Integer.MAX_VALUE||!valid(action,name))return result(Status.INVALID);
        if(Thread.currentThread().isInterrupted())return result(Status.UNAVAILABLE);
        final Transaction tx;
        try{tx=Objects.requireNonNull(source.begin());}
        catch(OwnerGroupCreate.UncertainTransactionException e){return result(Status.UNKNOWN);}
        catch(InterruptedException e){Thread.currentThread().interrupt();return result(Status.UNAVAILABLE);}
        catch(Exception e){return result(Status.UNAVAILABLE);}
        Preparation out=result(Status.UNAVAILABLE);boolean ended=false;
        try{
            Snapshot current=tx.snapshot((int)selected.id);
            checkInterrupted();
            out=current==null||!selected.same(current.group)?result(Status.STALE):
                new Preparation(Status.PREPARED,new Prepared(current,action,name));
        }catch(UnsupportedWitness e){out=result(Status.UNSUPPORTED);}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(Exception ignored){}
        finally{
            try{tx.end();ended=true;}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
            catch(Exception ignored){}
        }
        return ended?out:result(Status.UNKNOWN);
    }
    // Only a session ticket can call this package-private method with its
    // unforgeable Prepared object. No caller-controlled native identity.
    Status commit(Prepared p){
        if(p==null||!valid(p.action,p.newName))return Status.INVALID;
        if(Thread.currentThread().isInterrupted())return Status.UNAVAILABLE;
        final Transaction tx;
        try{tx=Objects.requireNonNull(source.begin());}
        catch(OwnerGroupCreate.UncertainTransactionException e){return Status.UNKNOWN;}
        catch(InterruptedException e){Thread.currentThread().interrupt();return Status.UNAVAILABLE;}
        catch(Exception e){return Status.UNAVAILABLE;}
        Status outcome=Status.ROLLED_BACK;boolean markAttempted=false,marked=false,ended=false,writeAttempted=false;
        try{
            Snapshot before=p.snapshot;int id=(int)before.group.id;
            Snapshot current=tx.snapshot(id);
            if(!before.same(current))outcome=Status.STALE;
            else{
                checkInterrupted();writeAttempted=true;
                boolean exact;
                if(p.action==Action.RENAME){
                    exact=tx.rename(current,p.newName)==1&&current.renamed(p.newName).same(tx.snapshot(id));
                }else{
                    exact=tx.unassign(id)==current.members.size()&&tx.unassigned(current)&&
                        new Snapshot(current.group,current.image,Collections.emptyList()).same(tx.snapshot(id))&&
                        tx.delete(id)==1&&tx.snapshot(id)==null&&tx.unassigned(current);
                }
                if(exact){
                    checkInterrupted();markAttempted=true;tx.markSuccessful();marked=true;
                }
            }
        }catch(UnsupportedWitness e){if(!writeAttempted)outcome=Status.UNSUPPORTED;}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(Exception ignored){}
        finally{
            try{tx.end();ended=true;}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
            catch(Exception ignored){}
        }
        if(!ended||(markAttempted&&!marked))return Status.UNKNOWN;
        return marked?Status.COMMITTED:outcome;
    }
}
