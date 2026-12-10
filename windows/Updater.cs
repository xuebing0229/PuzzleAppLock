using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Reflection;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using System.Windows;
using System.Windows.Controls;
namespace PuzzleAppLock {
 internal sealed class UpdateInfo {
  internal int Build; internal long Size; internal string Hash,Url;
 }
 internal static class Updater {
  const string Manifest="https://raw.githubusercontent.com/xuebing0229/PuzzleAppLock/update-manifest/latest.json";
  const string Api="https://api.github.com/repos/xuebing0229/PuzzleAppLock";
  internal static int CurrentBuild=>Assembly.GetExecutingAssembly().GetName().Version.Build;
  static readonly HttpClient Client=new HttpClient(new HttpClientHandler{AllowAutoRedirect=false}){Timeout=TimeSpan.FromSeconds(45)};
  static bool Allowed(Uri u)=>u.Scheme=="https"&&(u.Host=="api.github.com"||u.Host=="github.com"||u.Host.EndsWith(".githubusercontent.com",StringComparison.OrdinalIgnoreCase));
  static async Task<HttpResponseMessage> Get(string url){
   var uri=new Uri(url);
   for(int i=0;i<6;i++){
    if(!Allowed(uri))throw new InvalidOperationException("更新地址不受信任。");
    using(var req=new HttpRequestMessage(HttpMethod.Get,uri)){
     req.Headers.UserAgent.ParseAdd("PuzzleAppLock-Test-Updater/1");
     req.Headers.CacheControl=new CacheControlHeaderValue{NoCache=true};
     if(uri.Host=="api.github.com"){
      req.Headers.Accept.ParseAdd("application/vnd.github+json");
      req.Headers.Add("X-GitHub-Api-Version","2022-11-28");
     }
     var res=await Client.SendAsync(req,HttpCompletionOption.ResponseHeadersRead);
     if((int)res.StatusCode>=300&&(int)res.StatusCode<400&&res.Headers.Location!=null){uri=new Uri(uri,res.Headers.Location);res.Dispose();continue;}
     if(!res.IsSuccessStatusCode){var status=(int)res.StatusCode;bool limited=res.Headers.TryGetValues("X-RateLimit-Remaining",out var remaining)&&remaining.Contains("0");res.Dispose();throw new InvalidOperationException(limited?"GitHub 查询额度暂时耗尽。":"更新服务返回 HTTP "+status+"，请检查网络连接。");}
     return res;
    }
   }
   throw new InvalidOperationException("更新地址重定向过多。");
  }
  static async Task<UpdateInfo> StaticManifest(){
   using(var r=await Get(Manifest)){
    var json=new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(await r.Content.ReadAsStringAsync());
    if(Convert.ToInt32(json["schema"])!=1||(string)json["channel"]!="test")throw new IOException("更新清单格式错误。");
    int build=Convert.ToInt32(json["build"]);
    var a=(Dictionary<string,object>)json["windows"];
    string tag=(string)a["tag"],hash=(string)a["sha256"];
    var m=Regex.Match(tag,@"^test-windows-b(\d+)-r(\d+)$");
    long size=Convert.ToInt64(a["size_bytes"]);
    if(!m.Success||build<=0||int.Parse(m.Groups[1].Value)!=build||size<=0||size>50*1024*1024||!Regex.IsMatch(hash,@"^[0-9a-fA-F]{64}$"))throw new IOException("更新清单校验失败。");
    string name="PuzzleAppLock-Windows-Setup-"+m.Groups[2].Value+".exe";
    string url="https://github.com/xuebing0229/PuzzleAppLock/releases/download/"+tag+"/"+name;
    if((string)a["name"]!=name||(string)a["download_url"]!=url)throw new IOException("更新下载地址错误。");
    return new UpdateInfo{Build=build,Url=url,Size=size,Hash=hash};
   }
  }
  internal static async Task<UpdateInfo> Check(){
   try{var latest=await StaticManifest();return latest.Build>CurrentBuild?latest:null;}
   catch(Exception staticError){
    try{return await CheckApi();}
    catch(Exception apiError){throw new IOException("更新清单和备用接口均不可用："+staticError.Message+"；"+apiError.Message);}
   }
  }
  static async Task<UpdateInfo> CheckApi(){
   using(var r=await Get(Api+"/releases?per_page=100")){
    var data=new JavaScriptSerializer().DeserializeObject(await r.Content.ReadAsStringAsync()) as object[];
    UpdateInfo best=null;
    foreach(var raw in data??new object[0]){
     var release=(Dictionary<string,object>)raw;
     if(Convert.ToBoolean(release["draft"]))continue;
     var m=Regex.Match((string)release["tag_name"],@"^test-windows-b(\d+)-r(\d+)$");
     if(!m.Success||!int.TryParse(m.Groups[1].Value,out int build)||build<=CurrentBuild||(best!=null&&build<=best.Build))continue;
     var assets=release["assets"] as object[];
     foreach(var a in assets??new object[0]){
      var asset=(Dictionary<string,object>)a;
      if((string)asset["name"]!="PuzzleAppLock-Windows-Setup-"+m.Groups[2].Value+".exe")continue;
      var digest=asset.ContainsKey("digest")?asset["digest"] as string:null;
      if(digest==null||!Regex.IsMatch(digest,@"^sha256:[0-9a-fA-F]{64}$"))continue;
      long size=Convert.ToInt64(asset["size"]);if(size<=0||size>50*1024*1024)continue;
      best=new UpdateInfo{Build=build,Url="https://github.com/xuebing0229/PuzzleAppLock/releases/download/"+release["tag_name"]+"/"+asset["name"],Size=size,Hash=digest.Substring(7)};
     }
    }
    return best;
   }
  }
  internal static async Task<string> Download(UpdateInfo info,Action<int> progress){
   var dir=Path.Combine(Materials.Root,"updates");Directory.CreateDirectory(dir);
   var target=Path.Combine(dir,"PuzzleAppLock-Setup-"+info.Build+".exe");var part=target+".part";
   try{
    using(var r=await Get(info.Url))
    using(var input=await r.Content.ReadAsStreamAsync())
    using(var output=File.Create(part)){
     var buf=new byte[32768];long total=0;
     while(true){var readTask=input.ReadAsync(buf,0,buf.Length);if(await Task.WhenAny(readTask,Task.Delay(30000))!=readTask)throw new IOException("下载超时。");int n=await readTask;if(n==0)break;total+=n;if(total>info.Size)throw new IOException("更新文件大小不符。");await output.WriteAsync(buf,0,n);progress((int)(total*100/info.Size));}
     if(total!=info.Size)throw new IOException("更新下载不完整。");
    }
    using(var input=File.OpenRead(part))using(var sha=SHA256.Create()){
     var hex=BitConverter.ToString(sha.ComputeHash(input)).Replace("-","");
     if(!hex.Equals(info.Hash,StringComparison.OrdinalIgnoreCase))throw new IOException("更新文件完整性校验失败。");
    }
    if(File.Exists(target))File.Delete(target);File.Move(part,target);return target;
   }catch{if(File.Exists(part))File.Delete(part);throw;}
  }
 }
 internal sealed class UpdateWindow:Window{
  readonly TextBlock status=new TextBlock{TextWrapping=TextWrapping.Wrap,Margin=new Thickness(0,10,0,10)};
  readonly ProgressBar progress=new ProgressBar{Height=8,Minimum=0,Maximum=100};
  readonly Button check=new Button{Content="检查更新",Height=36};
  readonly Button download=new Button{Content="下载并安装",Height=36,IsEnabled=false};
  UpdateInfo info;bool busy;
  internal UpdateWindow(Window owner,Action exit){
   Owner=owner;Title="测试版更新";Width=420;SizeToContent=SizeToContent.Height;WindowStartupLocation=WindowStartupLocation.CenterOwner;
   var p=new StackPanel{Margin=new Thickness(16)};Content=p;
   p.Children.Add(new TextBlock{Text="当前测试构建："+Updater.CurrentBuild});
   p.Children.Add(check);p.Children.Add(status);p.Children.Add(progress);p.Children.Add(download);
   Closing+=(s,e)=>{if(busy)e.Cancel=true;};
   check.Click+=async(s,e)=>{
    SetBusy(true);info=null;status.Text="正在检查…";progress.Value=0;
    try{info=await Updater.Check();status.Text=info==null?"已经是最新测试版，或暂无已发布的新构建。":"发现测试版 "+info.Build+"，是否下载？";}
    catch(Exception ex){status.Text="检查失败："+ex.Message;}
    finally{SetBusy(false);}
   };
   download.Click+=async(s,e)=>{
    if(info==null)return;SetBusy(true);status.Text="正在下载…";
    try{var file=await Updater.Download(info,n=>progress.Value=n);status.Text="校验通过。";
     if(MessageBox.Show(this,"更新将退出应用锁并打开安装向导，是否继续？","安装更新",MessageBoxButton.YesNo)==MessageBoxResult.Yes){
      Process.Start(new ProcessStartInfo(file){UseShellExecute=true});busy=false;exit();return;
     }
    }catch(Exception ex){status.Text="更新失败："+ex.Message;}
    finally{SetBusy(false);}
   };
  }
  void SetBusy(bool value){busy=value;check.IsEnabled=!value;download.IsEnabled=!value&&info!=null;}
 }
}
