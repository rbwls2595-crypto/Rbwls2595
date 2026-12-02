package com.afterwork.vlog;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.*;
import android.graphics.Color;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private final GalleryBridge bridge = new GalleryBridge();
    private static final int PICK = 701;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(16,19,27));
        getWindow().setNavigationBarColor(Color.rgb(16,19,27));
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(16,19,27));
        setContentView(web);
        // Android 15+ edge-to-edge: keep the editor within system bars.
        web.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        web.requestApplyInsets();
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false); s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(false); s.setAllowUniversalAccessFromFileURLs(false);
        s.setMediaPlaybackRequiresUserGesture(false); s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setBlockNetworkLoads(true);
        web.addJavascriptInterface(bridge,"GalaxyBridge");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req){return true;}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params){
                if(chooser!=null)chooser.onReceiveValue(null); chooser=cb;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE);
                boolean audio=false; for(String t:params.getAcceptTypes())if(t!=null&&t.contains("audio/"))audio=true;
                i.setType(audio?"audio/*":"video/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try{startActivityForResult(i,PICK);}catch(Exception e){chooser.onReceiveValue(null);chooser=null;}
                return true;
            }
        });
        web.loadUrl("file:///android_asset/index.html");
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=PICK||chooser==null)return; Uri[] uris=null;
        if(result==RESULT_OK&&data!=null){
            if(data.getClipData()!=null){int count=data.getClipData().getItemCount();java.util.ArrayList<Uri> valid=new java.util.ArrayList<>();for(int i=0;i<count;i++){Uri u=data.getClipData().getItemAt(i).getUri();if(u!=null&&"content".equals(u.getScheme()))valid.add(u);}uris=valid.toArray(new Uri[0]);}
            else if(data.getData()!=null&&"content".equals(data.getData().getScheme()))uris=new Uri[]{data.getData()};
        }
        chooser.onReceiveValue(uris);chooser=null;
    }
    @Override protected void onDestroy(){ if(chooser!=null){chooser.onReceiveValue(null);chooser=null;}bridge.abortSave();if(web!=null){web.removeJavascriptInterface("GalaxyBridge");web.destroy();}super.onDestroy(); }
    public final class GalleryBridge {
        private Uri pending; private OutputStream out; private long bytes;
        @JavascriptInterface public void keepAwake(boolean enabled){runOnUiThread(()->{if(enabled)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);});}
        @JavascriptInterface public synchronized boolean beginSave(String mime){
            abortSave(); if(!"video/mp4".equals(mime)&&!"video/webm".equals(mime))return false;
            try{ContentValues v=new ContentValues();String ext=mime.equals("video/mp4")?".mp4":".webm";
                v.put(MediaStore.Video.Media.DISPLAY_NAME,"AfterWork_"+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date())+ext);
                v.put(MediaStore.Video.Media.MIME_TYPE,mime);v.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/AfterWork");v.put(MediaStore.Video.Media.IS_PENDING,1);
                pending=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,v);
                if(pending==null)return false;out=getContentResolver().openOutputStream(pending,"w");bytes=0;if(out==null){abortSave();return false;}return true;
            }catch(Exception e){abortSave();return false;}
        }
        @JavascriptInterface public synchronized boolean appendSave(String data){
            if(out==null||data==null||data.length()>300000)return false;
            try{byte[] chunk=Base64.decode(data,Base64.DEFAULT);out.write(chunk);bytes+=chunk.length;return true;}catch(Exception e){abortSave();return false;}
        }
        @JavascriptInterface public synchronized String finishVerifiedSave(int expectedWidth,int expectedHeight){
            org.json.JSONObject result=new org.json.JSONObject();
            android.media.MediaMetadataRetriever meta=new android.media.MediaMetadataRetriever();
            try{
                if(out==null||pending==null||bytes==0)throw new IllegalStateException("빈 영상 파일");
                out.close();out=null;
                meta.setDataSource(MainActivity.this,pending);
                int w=Integer.parseInt(meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int h=Integer.parseInt(meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                if(w!=expectedWidth||h!=expectedHeight)throw new IllegalStateException("실제 인코딩 해상도 "+w+"x"+h+"가 요청과 다릅니다. 낮은 해상도로 다시 시도하세요.");
                double fps=0;
                try{
                    long frames=Long.parseLong(meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT));
                    long millis=Long.parseLong(meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                    if(frames>0&&millis>0)fps=frames*1000.0/millis;
                }catch(Exception ignored){}
                ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.IS_PENDING,0);
                if(getContentResolver().update(pending,v,null,null)!=1)throw new IllegalStateException("갤러리 공개 실패");
                pending=null;bytes=0;
                result.put("ok",true);result.put("width",w);result.put("height",h);result.put("fps",fps);
            }catch(Exception e){abortSave();try{result.put("ok",false);result.put("error",e.getMessage()==null?"영상 검증 실패":e.getMessage());}catch(Exception ignored){}}
            finally{try{meta.release();}catch(Exception ignored){}}
            return result.toString();
        }
        @JavascriptInterface public synchronized boolean finishSave(){
            if(out==null||pending==null||bytes==0){abortSave();return false;}
            try{out.close();out=null;ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.IS_PENDING,0);if(getContentResolver().update(pending,v,null,null)!=1){abortSave();return false;}pending=null;bytes=0;return true;}catch(Exception e){abortSave();return false;}
        }
        @JavascriptInterface public synchronized void abortSave(){try{if(out!=null)out.close();}catch(Exception ignored){}out=null;if(pending!=null){try{getContentResolver().delete(pending,null,null);}catch(Exception ignored){}}pending=null;bytes=0;}
    }
}
