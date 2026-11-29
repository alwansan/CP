    // Read-only Android IMMS witness; never request show/hide or change app state.
    // Entry SearchView expands then clears focus (gk1 lines 1340-1421).
    // Previous trace proved unfinished original show/hide tokens overlapped the user's tap.
    private boolean queryImeEntryObserve(HomeDockObserver observer,String mode,String stage,int index,QueryFrame frame)throws Exception{
        require(("legacy".equals(mode)||"compose".equals(mode))&&("sample".equals(stage)||"pre-tap".equals(stage))&&index>=0&&index<=64,"bounded IME entry observation");
        String name=mode+"-"+stage+"-"+index+".txt";
        // UiAutomationConnection calls Runtime.exec(command), not a shell interpreter.
        // Invoke an explicit, fixed read-only script with one bounded filename.
        String raw=shell("sh /data/local/tmp/cp-home-query-ime-dump.sh "+name);
        Log.i(TAG,"CP_HOME_QUERY_IME_DUMP_TRANSPORT mode="+mode+" stage="+stage+" index="+index+" length="+raw.length()+" successMarker="+raw.startsWith("CP_IME_DUMP_EXIT=0\n")+" timeout="+raw.contains("DUMP TIMEOUT")+" filterSuccess="+raw.endsWith("CP_IME_FILTER_EXIT=0\n"));
        require(raw.startsWith("CP_IME_DUMP_EXIT=0\n")&&raw.endsWith("CP_IME_FILTER_EXIT=0\n")&&!raw.contains("DUMP TIMEOUT"),"complete read-only IMMS dump and bounded scan");
        java.util.regex.Matcher pending=java.util.regex.Pattern.compile("(?m)^[ \\t]*mLiveEntries: (\\d+) elements[ \\t]*\\r?$").matcher(raw);
        java.util.regex.Matcher shown=java.util.regex.Pattern.compile("(?m)^[ \\t]*mInputShown=(true|false)[ \\t]*\\r?$").matcher(raw);
        require(pending.find()&&shown.find(),"actual IME tracker and server visibility fields");
        int live=Integer.parseInt(pending.group(1));boolean inputShown=Boolean.parseBoolean(shown.group(1));
        require(!pending.find()&&!shown.find(),"unique IMMS fields");
        QueryFrame after=queryInspect(observer);
        boolean same=after!=null&&frame.same(after);
        boolean ready=live==0&&!inputShown&&same&&"false".equals(frame.ime)&&!frame.focused;
        Log.i(TAG,"CP_HOME_QUERY_IME_ENTRY_OBS mode="+mode+" stage="+stage+" index="+index+" file="+name+" live="+live+" shown="+inputShown+" sameFrame="+same+" editorFocus="+frame.focused+" ready="+ready);
        return ready;
    }
