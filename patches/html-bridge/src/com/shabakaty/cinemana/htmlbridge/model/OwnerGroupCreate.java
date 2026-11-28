package com.shabakaty.cinemana.htmlbridge.model;

import java.util.Objects;

/** Single explicit create, on the original serialized owner worker.
 * No ID, name-based deduplication, or mutable command handle escapes.
 * UNKNOWN is never a retry instruction. Source must not expose a nested
 * transaction supplied by a caller: the outer commit belongs to this operation.
 */
public final class OwnerGroupCreate {
    public enum Status { COMMITTED, INVALID, UNAVAILABLE, ROLLED_BACK, UNKNOWN }
    public interface Source { Transaction begin() throws Exception; }
    /** The source could not establish whether an attempted transaction was released. */
    public static final class UncertainTransactionException extends Exception {
        public UncertainTransactionException(Throwable cause){super("original transaction release uncertain",cause);}
    }
    public interface Transaction {
        long insert(String name) throws Exception;
        boolean matches(long generatedId,String name) throws Exception;
        void markSuccessful() throws Exception;
        void end() throws Exception;
    }
    private final Source source;
    public OwnerGroupCreate(Source source){this.source=Objects.requireNonNull(source);}
    public static boolean validName(String raw){
        if(raw==null||raw.isEmpty()||raw.length()>160||!raw.equals(OwnerPageRead.safeTitle(raw)))return false;
        // Reject Unicode whitespace-only names even where String.trim differs.
        return raw.codePoints().anyMatch(cp->!Character.isWhitespace(cp)&&!Character.isSpaceChar(cp));
    }
    public Status create(String name){
        if(!validName(name))return Status.INVALID;
        if(Thread.currentThread().isInterrupted())return Status.UNAVAILABLE;
        final Transaction tx;
        try{tx=Objects.requireNonNull(source.begin());}
        catch(InterruptedException e){Thread.currentThread().interrupt();return Status.UNAVAILABLE;}
        catch(UncertainTransactionException e){return Status.UNKNOWN;}
        catch(Exception e){return Status.UNAVAILABLE;} // no insert attempted
        boolean markAttempted=false,marked=false,ended=false;
        try{
            long id=tx.insert(name);
            if(id>0&&id<=Integer.MAX_VALUE&&tx.matches(id,name)&&!Thread.currentThread().isInterrupted()){
                markAttempted=true;tx.markSuccessful();marked=true;
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(Exception ignored){}
        finally{
            try{tx.end();ended=true;}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
            catch(Exception ignored){}
        }
        if(!ended||(markAttempted&&!marked))return Status.UNKNOWN;
        return marked?Status.COMMITTED:Status.ROLLED_BACK;
    }
}
