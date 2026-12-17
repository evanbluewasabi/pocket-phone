package dev.pocket;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
final class NowPlaying {
 static final String SCRIPT="""
 $ErrorActionPreference='Stop'
 Add-Type -AssemblyName System.Runtime.WindowsRuntime
 $manager=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]
 $props=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]
 $async=[System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
 function Resolve-Media($op,$type){
   $task=$async.MakeGenericMethod($type).Invoke($null,@($op))
   if(!$task.Wait(2500)){throw 'timeout'}
   $task.Result
 }
 function Format-Field([string]$value){[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($value.Substring(0,[Math]::Min(512,$value.Length))))}
 $mgr=Resolve-Media ($manager::RequestAsync()) $manager
 $last=''
 while($null -ne ($cmd=[Console]::ReadLine())){
   try{
     $s=$mgr.GetCurrentSession()
     if(!$s){$last='';[Console]::WriteLine('idle');continue}
     $info=Resolve-Media ($s.TryGetMediaPropertiesAsync()) $props
     $key=$s.SourceAppUserModelId+'|'+$info.Title+'|'+$info.Artist
     $p=$s.GetPlaybackInfo()
     $t=$s.GetTimelineProperties()
     $pos=$t.Position.TotalMilliseconds
     $end=$t.EndTime.TotalMilliseconds
     $running=$p.PlaybackStatus.ToString() -eq 'Playing'
     if($running){
       $age=([DateTimeOffset]::Now-$t.LastUpdatedTime).TotalMilliseconds
       if($age -gt 0 -and $age -lt 86400000){$pos+=$age}
     }
     $pos=[Math]::Max(0.0,[Math]::Min($end,$pos))
     $ok=$true
     if($cmd -ne 'read' -and $key -eq $last){
       switch($cmd){
         'toggle' {$ok=Resolve-Media ($s.TryTogglePlayPauseAsync()) ([bool])}
         'prev' {$ok=Resolve-Media ($s.TrySkipPreviousAsync()) ([bool])}
         'next' {$ok=Resolve-Media ($s.TrySkipNextAsync()) ([bool])}
         default {
           if($end -le 0){$ok=$false}
           else{
             if($cmd -eq 'back'){$goal=$pos-10000}
             elseif($cmd -eq 'forward'){$goal=$pos+10000}
             else{$goal=$end*[int]$cmd/100}
             $goal=[Math]::Max(0.0,[Math]::Min($end,$goal))
             $ok=Resolve-Media ($s.TryChangePlaybackPositionAsync([long]($goal*10000))) ([bool])
             if($ok){$pos=$goal}
           }
         }
       }
     }
     $cover='='
     if($key -ne $last -or ($retryArt -and $info.Thumbnail)){
       $cover='-'
       $retryArt=$null -eq $info.Thumbnail
       if($info.Thumbnail){
         $stream=$null
         $reader=$null
         try{
           $type=[Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime]
           $stream=Resolve-Media ($info.Thumbnail.OpenReadAsync()) $type
           $reader=[IO.WindowsRuntimeStreamExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsStream' -and $_.GetParameters().Count -eq 1 } | Select-Object -First 1
           $reader=$reader.Invoke($null,@($stream))
           if($reader.Length -gt 0 -and $reader.Length -le 2097152){
             $bytes=New-Object byte[] ([int]$reader.Length)
             $offset=0
             while($offset -lt $bytes.Length){
               $n=$reader.Read($bytes,$offset,$bytes.Length-$offset)
               if(!$n){break}
               $offset+=$n
             }
             if($offset -eq $bytes.Length){$cover=[Convert]::ToBase64String($bytes)}
           }
         }catch{}finally{if($reader){$reader.Dispose()}}
       }
     }
     $last=$key
     [Console]::WriteLine((@('track',(Format-Field $info.Title),(Format-Field $info.Artist),[long]$pos,[long]$end,[int]$running,[int]$ok,$cover) -join '|'))
   }catch{[Console]::WriteLine('error')}
 }
 """;
 record Track(String title,String artist,long pos,long duration,boolean playing){}
 volatile Track state=new Track("Connecting...","Windows media",0,0,false);
 volatile long unsupported;
 volatile int[] cover;
 static int[] artwork(String data){
   if(data.length()<8||data.length()>2800000)return null;
   try(var input=new javax.imageio.stream.MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(Base64.getDecoder().decode(data)))){
     var readers=javax.imageio.ImageIO.getImageReaders(input);
     if(!readers.hasNext())return null;
     var reader=readers.next();
     try{
       reader.setInput(input);
       int w=reader.getWidth(0),h=reader.getHeight(0),side=Math.min(w,h);
       if(side<1||Math.max(w,h)>4096)return null;
       var param=reader.getDefaultReadParam();
       param.setSourceRegion(new java.awt.Rectangle((w-side)/2,(h-side)/2,side,side));
       int step=Math.max(1,side/192);
       param.setSourceSubsampling(step,step,0,0);
       return Pictures.resize(reader.read(0,param),128,128).getRGB(0,0,128,128,null,0,128);
     }finally{reader.dispose();}
   }catch(Exception ignored){return null;}
 }
 volatile Process process;
 volatile boolean closed;
 final BlockingQueue<String> commands=new ArrayBlockingQueue<>(5);
 static String decode(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}§]"," ");}
 void accept(String line){
   if(!line.startsWith("track|"))cover=null;
   if(line.equals("idle"))state=new Track("Nothing playing","Start media on PC",0,0,false);
   else if(line.startsWith("track|")){
     String[] a=line.split("[|]");
     if(a.length>7&&!a[7].equals("="))cover=artwork(a[7]);
     state=new Track(decode(a[1]),decode(a[2]),Long.parseLong(a[3]),Long.parseLong(a[4]),a[5].equals("1"));
     if(a[6].equals("0"))unsupported=System.currentTimeMillis()+1800;
   }else state=new Track("Media unavailable","Check player",0,0,false);
 }
 void run(){
   try{
     if(!System.getProperty("os.name").startsWith("Windows")){state=new Track("Windows only","",0,0,false);return;}
     String exe=System.getenv("SystemRoot")+"/System32/WindowsPowerShell/v1.0/powershell.exe";
     process=new ProcessBuilder(exe,"-NoProfile","-NonInteractive","-WindowStyle","Hidden","-Command",SCRIPT).redirectError(ProcessBuilder.Redirect.DISCARD).start();
     try(var in=process.inputReader();var out=process.outputWriter()){
       while(!closed){
         String action=commands.poll();
         out.write(action==null?"read":action);out.newLine();out.flush();
         String line=in.readLine();if(line==null)throw new java.io.EOFException();
         accept(line);
         for(int i=0;i<(action==null?10:2)&&!closed&&commands.isEmpty();i++)Thread.sleep(40);
       }
     }
   }catch(Exception ex){accept("error");}
   finally{close();}
 }
 void close(){closed=true;if(process!=null&&process.isAlive())process.destroy();}
}
