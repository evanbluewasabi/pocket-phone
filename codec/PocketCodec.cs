using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading;

// Bounded stdin/stdout only, with the operating system's H.264 transforms.
// No file, screen, microphone, network, or other source is opened here.
static class PocketCodec {
    const int W=432,H=624,FPS=30, NV12Bytes=W*H*3/2, NeedInput=unchecked((int)0xC00D6D72),
              StreamChange=unchecked((int)0xC00D6D61);
    static Guid Enc=new Guid("6ca50344-051a-4ded-9779-a43305165e35"),Dec=new Guid("62ce7e72-4c71-4d20-b15d-452831a87d9d"),
      Mft=new Guid("bf94c121-5b05-4e6f-8000-ba598961414d"),Api=new Guid("901db4c7-31ce-41a2-85dc-8fa0bf41b8da"),
      Major=new Guid("48eba18e-f8c9-4687-bf11-0a74c9f96a8f"),Subtype=new Guid("f7e34c9a-42e8-4714-b74b-cb29d72c35e5"),
      Size=new Guid("1652c33d-d6b2-4012-b834-72030849a37d"),Rate=new Guid("c459a2e8-3d2c-4e44-b132-fee5156c7bb0"),
      Aspect=new Guid("c6376a1e-8d0a-4027-be45-6d9a0ad39bb6"),Interlace=new Guid("e2724bb8-e676-4806-b4b2-a8d6efb44ccd"),
      Bitrate=new Guid("20332624-fb0d-4d9e-bd0d-cbf6786c102e"),Profile=new Guid("ad76a80b-2d5c-4e0b-b375-64e520137036"),
      Stride=new Guid("644b4e48-1e02-4516-b0eb-c01ca9d49ac6"),
      LowLatency=new Guid("9c27891a-ed7a-40e1-88e8-b22727a024ee"),
      Gop=new Guid("95f31b26-95a4-41aa-9303-246a7fc6eef1"),
      RateControl=new Guid("1c0608e9-370c-4710-8a58-cb6181c42423"),
      MeanBitrate=new Guid("f7222374-2144-4815-b550-a37f8e12ee52"),
      Vid=FourCC("vids"), NV12=FourCC("NV12"), H264=FourCC("H264");
    static Guid FourCC(string code) {
        uint f=(uint)(code[0]|code[1]<<8|code[2]<<16|code[3]<<24);
        return new Guid(f.ToString("x8")+"-0000-0010-8000-00aa00389b71");
    }
    [DllImport("ole32.dll")] static extern int CoInitializeEx(IntPtr p,int f);
    [DllImport("ole32.dll")] static extern void CoUninitialize();
    [DllImport("ole32.dll")] static extern int CoCreateInstance(ref Guid c,IntPtr p,int ctx,ref Guid iid,out IntPtr result);
    [DllImport("mfplat.dll")] static extern int MFStartup(int v,int f);
    [DllImport("mfplat.dll")] static extern int MFShutdown();
    [DllImport("mfplat.dll")] static extern int MFCreateMediaType(out IntPtr p);
    [DllImport("mfplat.dll")] static extern int MFCreateSample(out IntPtr p);
    [DllImport("mfplat.dll")] static extern int MFCreateMemoryBuffer(int size,out IntPtr p);

    [StructLayout(LayoutKind.Sequential)] struct StreamInfo {public int Flags,Bytes,Alignment;}
    [StructLayout(LayoutKind.Sequential)] struct Output {public int Stream;public IntPtr Sample;public int Status;public IntPtr Events;}
    [StructLayout(LayoutKind.Explicit,Size=24)] struct Variant {
        [FieldOffset(0)] public ushort Type; [FieldOffset(8)] public int I;
    }
    delegate int Set32(IntPtr p,ref Guid key,int value);
    delegate int Get32(IntPtr p,ref Guid key,out int value);
    delegate int Set64(IntPtr p,ref Guid key,long value);
    delegate int SetGuid(IntPtr p,ref Guid key,ref Guid value);
    delegate int GetGuid(IntPtr p,ref Guid key,out Guid value);
    delegate int SetVariant(IntPtr p,ref Guid key,ref Variant value);
    delegate int Stream(IntPtr p,int id,out StreamInfo info);
    delegate int TypeSet(IntPtr p,int id,IntPtr t,int flags);
    delegate int TypeGet(IntPtr p,int id,int index,out IntPtr type);
    delegate int CurrentType(IntPtr p,int id,out IntPtr type);
    delegate int Message(IntPtr p,int code,IntPtr arg);
    delegate int OutputCall(IntPtr p,int flags,int count,ref Output buffer,out int status);
    delegate int AddBuffer(IntPtr p,IntPtr buffer);
    delegate int GetBuffer(IntPtr p,out IntPtr buffer);
    delegate int LockBuffer(IntPtr p,out IntPtr data,out int max,out int current);
    delegate int NoArgs(IntPtr p);
    delegate int BufferSize(IntPtr p,int len);
    delegate int SetTime(IntPtr p,long value);
    delegate int GetTime(IntPtr p,out long value);
    static T Slot<T>(IntPtr p,int n) where T:class {
        return Marshal.GetDelegateForFunctionPointer(Marshal.ReadIntPtr(Marshal.ReadIntPtr(p),n*IntPtr.Size),typeof(T)) as T;
    }
    static void Ok(int hr,string note){if(hr<0)throw new Exception(note+" HRESULT=0x"+hr.ToString("X8"));}
    static void Release(IntPtr p){if(p!=IntPtr.Zero)Marshal.Release(p);}
    static long Ratio(int a,int b){return ((long)a<<32)|(uint)b;}
    static void InitType(IntPtr t,ref Guid format,bool output,int bitrate){
        Ok(Slot<SetGuid>(t,24)(t,ref Major,ref Vid),"major video");
        Ok(Slot<SetGuid>(t,24)(t,ref Subtype,ref format),"video subtype");
        Ok(Slot<Set64>(t,22)(t,ref Size,Ratio(W,H)),"size");
        Ok(Slot<Set64>(t,22)(t,ref Rate,Ratio(FPS,1)),"fps");
        Ok(Slot<Set64>(t,22)(t,ref Aspect,Ratio(1,1)),"aspect");
        Ok(Slot<Set32>(t,21)(t,ref Interlace,2),"progressive");
        if (output){
            Ok(Slot<Set32>(t,21)(t,ref Bitrate,bitrate),"bitrate");
            Ok(Slot<Set32>(t,21)(t,ref Profile,66),"baseline/no B frames");
        }else Ok(Slot<Set32>(t,21)(t,ref Stride,W),"NV12 stride");
    }
    static void On(IntPtr transform){
        Ok(Slot<Message>(transform,23)(transform,0x10000000,IntPtr.Zero),"begin streaming");
        Ok(Slot<Message>(transform,23)(transform,0x10000003,IntPtr.Zero),"start stream");
    }
    static void Prop(IntPtr com,ref Guid name,ushort variantType,int value,string label){
        var v=new Variant{Type=variantType,I=value};
        int hr=Slot<SetVariant>(com,9)(com,ref name,ref v);
        Console.WriteLine("ICodecAPI "+label+" "+hr.ToString("X8"));
    }
    static IntPtr MakeSample(byte[] raw,int capacity,long time) {
        IntPtr sample=IntPtr.Zero,b=IntPtr.Zero;
        Ok(MFCreateSample(out sample),"create sample");
        try{
            Ok(MFCreateMemoryBuffer(capacity,out b),"create buffer");
            if(raw!=null){
                IntPtr to;int a,c;Ok(Slot<LockBuffer>(b,3)(b,out to,out a,out c),"lock input");
                try{Marshal.Copy(raw,0,to,raw.Length);}
                finally{Ok(Slot<NoArgs>(b,4)(b),"unlock input");}
                Ok(Slot<BufferSize>(b,6)(b,raw.Length),"input length");
                Ok(Slot<SetTime>(sample,36)(sample,time),"sample timestamp");
                Ok(Slot<SetTime>(sample,38)(sample,10000000L/FPS),"sample duration");
            }
            Ok(Slot<AddBuffer>(sample,42)(sample,b),"add buffer");
            return sample;
        }catch{Release(sample);throw;}
        finally{Release(b);}
    }
    static byte[] Bytes(IntPtr sample,out long time) {
        IntPtr b=IntPtr.Zero;
        time=0;
        Ok(Slot<GetTime>(sample,35)(sample,out time),"output timestamp");
        try{
            Ok(Slot<GetBuffer>(sample,41)(sample,out b),"contiguous output");
            IntPtr p;int max,n;
            Ok(Slot<LockBuffer>(b,3)(b,out p,out max,out n),"lock output");
            try{
                if(n<1||n>1048576)throw new Exception("Unexpected output length "+n);
                var raw=new byte[n];Marshal.Copy(p,raw,0,n);return raw;
            }finally{Ok(Slot<NoArgs>(b,4)(b),"unlock output");}
        }finally{Release(b);}
    }
    static void Feed(IntPtr encoder,byte[] bytes,long t){
       var s=MakeSample(bytes,bytes.Length,t);
       try{Ok(Slot<TypeSet>(encoder,24)(encoder,0,s,0),"ProcessInput");}
       finally{Release(s);}
    }
    static int Out(IntPtr transform,out byte[] bytes,out long time){
        bytes=null;time=0;
        StreamInfo info;
        Ok(Slot<Stream>(transform,7)(transform,0,out info),"out stream info");
        var init=(info.Flags&0x100)!=0?IntPtr.Zero:MakeSample(null,Math.Max(info.Bytes,NV12Bytes),0);
        var output=new Output{Sample=init};int status;
        try{
            int hr=Slot<OutputCall>(transform,25)(transform,0,1,ref output,out status);
            if(hr<0)return hr;
            if(output.Sample==IntPtr.Zero)throw new Exception("Transform produced no sample");
            bytes=Bytes(output.Sample,out time);return hr;
        }finally{
            Release(output.Events);
            if(output.Sample!=init)Release(output.Sample);
            Release(init);
        }
    }
    static int PreferNv12(IntPtr decoder){
        int last=0;
        for(int i=0;i<32;i++){
            IntPtr format;
            int hr=Slot<TypeGet>(decoder,14)(decoder,0,i,out format);
            if(hr<0)return last==0?hr:last;
            try{
                Guid type;
                if(Slot<GetGuid>(format,10)(format,ref Subtype,out type)<0||type!=NV12)continue;
                last=Slot<TypeSet>(decoder,16)(decoder,0,format,0);
                if(last>=0)return 0;
            }finally{Release(format);}
        }
        return last;
    }
    static int Byte(int c){return c<0?0:c>255?255:c;}
    static byte[] Yuv(byte[] pixels){
        var outp=new byte[NV12Bytes]; int ysize=W*H;
        for(int y=0;y<H;y+=2)for(int x=0;x<W;x+=2){
            int r=0,g=0,b=0;
            for(int j=0;j<2;j++)for(int i=0;i<2;i++){
                int off=(y+j)*W+x+i,k=off*4;
                // File is big-endian ARGB, explicitly convert to limited-range BT.601.
                int rr=pixels[k+1],gg=pixels[k+2],bb=pixels[k+3];
                r+=rr;g+=gg;b+=bb;
                outp[off]=(byte)Byte(16+((66*rr+129*gg+25*bb+128)>>8));
            }
            int uv=ysize+y/2*W+x;
            outp[uv]=(byte)Byte(128+((-38*r-74*g+112*b+512)>>10));
            outp[uv+1]=(byte)Byte(128+((112*r-94*g-18*b+512)>>10));
        }
        return outp;
    }
    const int TargetBitrate=2800000, MaxAu=42000;
    static IntPtr Encoder(){
        IntPtr enc=IntPtr.Zero,input=IntPtr.Zero,output=IntPtr.Zero,api;
        try{
            Ok(CoCreateInstance(ref Enc,IntPtr.Zero,1,ref Mft,out enc),"H.264 encoder");
            if(Marshal.QueryInterface(enc,ref Api,out api)>=0){
                try{
                    Put(api,ref LowLatency,11,-1);Put(api,ref RateControl,19,0);
                    Put(api,ref MeanBitrate,19,TargetBitrate);Put(api,ref Gop,19,30);
                }finally{Release(api);}
            }
            Ok(MFCreateMediaType(out input),"input type");
            Ok(MFCreateMediaType(out output),"output type");
            InitType(input,ref NV12,false,TargetBitrate);InitType(output,ref H264,true,TargetBitrate);
            Ok(Slot<TypeSet>(enc,16)(enc,0,output,0),"H.264 output");
            Ok(Slot<TypeSet>(enc,15)(enc,0,input,0),"NV12 input");On(enc);
            return enc;
        }catch{Release(enc);throw;}
        finally{Release(input);Release(output);}
    }
    static IntPtr Decoder(){
        IntPtr dec=IntPtr.Zero,t=IntPtr.Zero,api;
        try{
            Ok(CoCreateInstance(ref Dec,IntPtr.Zero,1,ref Mft,out dec),"H.264 decoder");
            if(Marshal.QueryInterface(dec,ref Api,out api)>=0){
                try{Put(api,ref LowLatency,19,1);}finally{Release(api);}
            }
            Ok(MFCreateMediaType(out t),"decoder input media");
            InitType(t,ref H264,true,TargetBitrate);
            Ok(Slot<TypeSet>(dec,15)(dec,0,t,0),"decoder H.264 input");
            Ok(PreferNv12(dec),"decoder NV12 output");On(dec);
            return dec;
        }catch{Release(dec);throw;}
        finally{Release(t);}
    }
    static void Put(IntPtr api,ref Guid key,ushort type,int value){
        var v=new Variant{Type=type,I=value};
        Ok(Slot<SetVariant>(api,9)(api,ref key,ref v),"codec property");
    }
    static byte[] Rgb(byte[] raw,int stride){
        int area=stride*H;
        if(stride<W||stride>W+128||raw.Length!=area+area/2)throw new IOException("Unexpected decoded layout");
        var outp=new byte[W*H*4];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int yy=raw[y*stride+x]-16,pos=area+y/2*stride+(x&~1);
            int u=raw[pos]-128,v=raw[pos+1]-128;
            int i=(y*W+x)*4;
            outp[i]=255;outp[i+1]=(byte)Byte((298*yy+409*v+128)>>8);
            outp[i+2]=(byte)Byte((298*yy-100*u-208*v+128)>>8);
            outp[i+3]=(byte)Byte((298*yy+516*u+128)>>8);
        }
        return outp;
    }
    static int SignedSwap(int n){
        return ((n&255)<<24)|((n&65280)<<8)|((n>>8)&65280)|((int)((uint)n>>24));
    }
    static void Main(){
        bool com=false,mf=false;IntPtr encoder=IntPtr.Zero,decoder=IntPtr.Zero;
        try{
            Ok(CoInitializeEx(IntPtr.Zero,0),"COM");com=true;
            Ok(MFStartup(0x20070,1),"MF startup without sockets");mf=true;
            using(var input=new BinaryReader(Console.OpenStandardInput()))
            using(var output=new BinaryWriter(Console.OpenStandardOutput())){
                output.Write(SignedSwap(0x504b5431));output.Flush();   // PKT1
                long encFrame=0,decFrame=0;
                int stride=W;
                for(;;){
                    byte op;
                    try{op=input.ReadByte();}
                    catch(EndOfStreamException){break;}
                    int len=SignedSwap(input.ReadInt32());
                    bool encode=(op&127)==1,decode=(op&127)==2,reset=(op&128)!=0;
                    if(!encode&&!decode || encode&&len!=W*H*4 || decode&&(len<=0||len>MaxAu))break;
                    var body=input.ReadBytes(len);if(body.Length!=len)break;
                    byte[] bytes;long pts;
                    if(encode){
                        if(reset&&encoder!=IntPtr.Zero){Release(encoder);encoder=IntPtr.Zero;}
                        if(encoder==IntPtr.Zero)encoder=Encoder();
                        Feed(encoder,Yuv(body),encFrame++*10000000L/FPS);
                        Ok(Out(encoder,out bytes,out pts),"encode frame");
                        if(bytes.Length>MaxAu){
                            // Notify Java without returning an oversize unit. Java
                            // sends a JPEG and requests a new independent frame.
                            output.Write(0);output.Flush();continue;
                        }
                    }else{
                        if(reset&&decoder!=IntPtr.Zero){
                            Ok(Slot<Message>(decoder,23)(decoder,0,IntPtr.Zero),"flush decode");
                            Ok(Slot<Message>(decoder,23)(decoder,0x10000003,IntPtr.Zero),"restart decode");
                        }
                        if(decoder==IntPtr.Zero)decoder=Decoder();
                        Feed(decoder,body,decFrame++*10000000L/FPS);
                        int hr=Out(decoder,out bytes,out pts);
                        if(hr==StreamChange){
                            Ok(PreferNv12(decoder),"renegotiate NV12");
                            IntPtr t;
                            Ok(Slot<CurrentType>(decoder,18)(decoder,0,out t),"get decoded type");
                            try{
                                int s;
                                if(Slot<Get32>(t,7)(t,ref Stride,out s)>=0&&s>0)stride=s;
                            }finally{Release(t);}
                            hr=Out(decoder,out bytes,out pts);
                        }
                        Ok(hr,"decode frame");
                        bytes=Rgb(bytes,stride);
                    }
                    output.Write(SignedSwap(bytes.Length));output.Write(bytes);output.Flush();
                }
            }
        }catch(Exception){Environment.ExitCode=1;}
        finally {
            Release(encoder);Release(decoder);
            if(mf)MFShutdown();if(com)CoUninitialize();
        }
    }
}