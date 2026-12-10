using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Windows.Media.Imaging;
namespace PuzzleAppLock {
 internal sealed class Tile {internal string Path;internal int Category;}
 internal static class Materials {
  internal static readonly string Root=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"PuzzleAppLock");
  internal static readonly string[] Names={"portrait","item","decoy"};
  internal static List<Tile> Tiles()=>Names.SelectMany((name,i)=>Directory.Exists(Path.Combine(Root,name))?Directory.GetFiles(Path.Combine(Root,name),"*.png").Select(p=>new Tile{Path=p,Category=i}):Enumerable.Empty<Tile>()).ToList();
  internal static BitmapSource Load(string path){var image=new BitmapImage();image.BeginInit();image.CacheOption=BitmapCacheOption.OnLoad;image.UriSource=new Uri(path);image.DecodePixelWidth=1200;image.EndInit();image.Freeze();return image;}
  internal static void Import(string path,int category){
   var image=Load(path);int w=image.PixelWidth,h=image.PixelHeight;
   if(category==0 && (w<3||h<3))throw new InvalidDataException("人像尺寸过小");
   var dir=Path.Combine(Root,Names[category]);Directory.CreateDirectory(dir);
   string id=Guid.NewGuid().ToString("N");
   var written=new List<string>();
   try{
    for(int i=0;i<(category==0?9:1);i++){
     BitmapSource tile=image;
     if(category==0){int x=i%3,y=i/3,l=Core.puzzle_edge(w,x),t=Core.puzzle_edge(h,y);
      tile=new CroppedBitmap(image,new System.Windows.Int32Rect(l,t,Core.puzzle_edge(w,x+1)-l,Core.puzzle_edge(h,y+1)-t));}
     var scale=Math.Min(1.0,384.0/Math.Max(tile.PixelWidth,tile.PixelHeight));
     if(scale<1)tile=new TransformedBitmap(tile,new System.Windows.Media.ScaleTransform(scale,scale));
     var target=Path.Combine(dir,id+"-"+i+".png");written.Add(target);
     using(var stream=File.Create(target)){var encoder=new PngBitmapEncoder();encoder.Frames.Add(BitmapFrame.Create(tile));encoder.Save(stream);}
    }
   }catch{foreach(var p in written)File.Delete(p);throw;}
  }
 }
}
