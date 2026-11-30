from pathlib import Path
import re,sys
root=Path(sys.argv[1]);source=next(root.rglob('SimpleStorageHelper.java')).read_text();start=source.index('    private static final String KEY_CONFIG_TREE');end=source.index('    private static String configPath',start)
actual=source[start:end]
# The actual Java methods above execute unchanged on minimal provider/permission models.
head='''import java.util.*;import java.io.*;
public class TestConfigDiscovery {
 static final String PREFS="storage",TAG="test",IRIS_CONFIGS_DIR_NAME="Configs";
 static boolean backend=true;
 static boolean isDownloadsBackend(Context c){return backend;}
 static boolean ensureIrisStorageHierarchy(Context c){return true;}
 static Uri downloadsCollection(){return new Uri("media","downloads");}
 static String downloadsRelativeDirectory(String p){return "Download/Iris Camera/Configs/";}
 static DocumentFile getIrisCameraFolder(Context c){return null;}
 static class FileManager {static File sPHOTON_DIR=new File(".");}
 static class Build {static class VERSION{static int SDK_INT=35;}static class VERSION_CODES{static final int R=30;}}
 static class Log{static void e(String t,String m){}}
 static class Uri{String authority,id;Uri(String a,String i){authority=a;id=i;}String getAuthority(){return authority;}static Uri parse(String s){String[] p=s.split("\\\\|",2);return new Uri(p[0],p[1]);}public String toString(){return authority+"|"+id;}public boolean equals(Object o){return o instanceof Uri&&toString().equals(o.toString());}public int hashCode(){return toString().hashCode();}}
 static class DocumentsContract{static Uri buildDocumentUri(String a,String id){return new Uri(a,id);}static String getTreeDocumentId(Uri u){return u.id;}}
 static class Intent{static final int FLAG_GRANT_READ_URI_PERMISSION=1,FLAG_GRANT_WRITE_URI_PERMISSION=2;}
 static class UriPermission {Uri u;int flags;UriPermission(Uri u,int f){this.u=u;flags=f;}boolean isReadPermission(){return (flags&1)!=0;}Uri getUri(){return u;}}
 static class ContentResolver{List<UriPermission> grants=new ArrayList<>();boolean readOnly=false,deny=false;String[] own={"Saved.xml","Same.XML","invalid.txt"};void takePersistableUriPermission(Uri u,int f){if(deny||readOnly&&(f&2)!=0)throw new SecurityException();grants.add(new UriPermission(u,f));}List<UriPermission> getPersistedUriPermissions(){return grants;}Cursor query(Uri u,String[] a,String s,String[] args,String order){return new Cursor(own);}}
 static class Cursor implements AutoCloseable{String[] names;int i=-1;Cursor(String[] a){names=a;}boolean moveToNext(){return ++i<names.length;}String getString(int n){return names[i];}public void close(){}}
 static class MediaStore{static class MediaColumns{static String DISPLAY_NAME="name",RELATIVE_PATH="path";}}
 static class Pref{Map<String,String> data=new HashMap<>();String getString(String key,String def){return data.getOrDefault(key,def);}Pref edit(){return this;}Pref putString(String k,String v){data.put(k,v);return this;}boolean commit(){return true;}}
 static class Context{static int MODE_PRIVATE=0;ContentResolver r=new ContentResolver();Pref p=new Pref();ContentResolver getContentResolver(){return r;}Pref getSharedPreferences(String k,int m){return p;}}
 static class DocumentFile{String name;boolean dir;static boolean available=true;static DocumentFile folder=new DocumentFile("Configs",true);DocumentFile(String n,boolean d){name=n;dir=d;}static DocumentFile fromTreeUri(Context c,Uri u){return available?folder:null;}boolean isDirectory(){return dir;}boolean canRead(){return available;}boolean isFile(){return !dir;}String getName(){return name;}DocumentFile[] listFiles(){return new DocumentFile[]{new DocumentFile("Copied.xml",false),new DocumentFile("Same.XML",false),new DocumentFile("Directory.xml",true),new DocumentFile(".hidden.xml",false),new DocumentFile("Wrong.txt",false)};}DocumentFile findFile(String n){return null;}}
'''
actual=actual.replace('android.content.Intent.','Intent.').replace('android.content.UriPermission','UriPermission')
tail='''static void ck(boolean b){if(!b)throw new AssertionError();}public static void main(String[]a){Context c=new Context();Uri target=configPickerStart(c);ck(needsConfigFolderGrant(c));ck(Arrays.equals(listBackupFileNames(c),new String[]{"Same.XML","Saved.xml"}));ck(!grantConfigFolder(c,new Uri("media","primary:Download/Iris Camera/Configs")));ck(!grantConfigFolder(c,new Uri("com.android.externalstorage.documents","primary:Download")));ck(grantConfigFolder(c,target));ck(!needsConfigFolderGrant(c));ck(Arrays.equals(listBackupFileNames(c),new String[]{"Copied.xml","Same.XML","Saved.xml"}));c.r.grants.clear();ck(needsConfigFolderGrant(c));ck(listBackupFileNames(c).length==2);c.r.readOnly=true;ck(grantConfigFolder(c,target));ck(listBackupFileNames(c).length==3);c.r.grants.clear();c.r.deny=true;ck(!grantConfigFolder(c,target));ck(needsConfigFolderGrant(c));backend=false;ck(configPickerStart(c)==null&&!needsConfigFolderGrant(c));System.out.println("PASS actual config discovery methods on modeled providers: owned/copied files, dedup, wrong folder/provider, read-only grant, revoked/denied access, non-XML and directory rejection");}}
'''
Path(sys.argv[2]).write_text(head+actual+tail)
