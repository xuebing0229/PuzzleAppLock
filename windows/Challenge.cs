using System;
using System.Linq;
using System.IO;
using System.Text;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Media;
using System.Windows.Media.Animation;
namespace PuzzleAppLock {
 internal sealed class Challenge:Window {
  readonly UniformGrid grid=new UniformGrid{Rows=3,Columns=3,Width=360,Height=360,HorizontalAlignment=HorizontalAlignment.Center}; readonly TextBlock message=new TextBlock{Margin=new Thickness(8),TextWrapping=TextWrapping.Wrap};
  int answer,selected; internal bool Passed{get;private set;}
  internal Challenge(string title){
   Title=title;Width=420;SizeToContent=SizeToContent.Height;WindowStartupLocation=WindowStartupLocation.CenterScreen;ResizeMode=ResizeMode.NoResize;Topmost=true;
   var panel=new StackPanel{Margin=new Thickness(16)};Content=panel;
   panel.Children.Add(new TextBlock{Text=ReadPrompt(),FontSize=20,TextWrapping=TextWrapping.Wrap,Margin=new Thickness(0,0,0,8)});
   panel.Children.Add(grid);panel.Children.Add(message);
   var submit=new Button{Content="验证",Height=40,Margin=new Thickness(0,8,0,0)};
   submit.Click+=(s,e)=>{if(Core.Matches(answer,selected)){Passed=true;Close();}else{Reload();message.Text="验证未通过，请重试。";}};
   panel.Children.Add(submit);
   var cancel=new Button{Content="返回",Height=32,Margin=new Thickness(0,5,0,0)};cancel.Click+=(s,e)=>Close();panel.Children.Add(cancel);
   Reload();
  }
  static string ReadPrompt(){
   using(var stream=typeof(Challenge).Assembly.GetManifestResourceStream("PuzzleAppLock.ChallengePrompt.txt"))
   using(var reader=new StreamReader(stream,Encoding.UTF8))
    return reader.ReadToEnd().Trim();
  }
  static void Bounce(ScaleTransform scale){
   if(!SystemParameters.ClientAreaAnimation)return;
   var animation=new DoubleAnimationUsingKeyFrames{Duration=new Duration(TimeSpan.FromMilliseconds(210))};
   animation.KeyFrames.Add(new LinearDoubleKeyFrame(scale.ScaleX,KeyTime.FromTimeSpan(TimeSpan.Zero)));
   animation.KeyFrames.Add(new LinearDoubleKeyFrame(0.92,KeyTime.FromTimeSpan(TimeSpan.FromMilliseconds(70))));
   animation.KeyFrames.Add(new LinearDoubleKeyFrame(1.015,KeyTime.FromTimeSpan(TimeSpan.FromMilliseconds(140))));
   animation.KeyFrames.Add(new LinearDoubleKeyFrame(1,KeyTime.FromTimeSpan(TimeSpan.FromMilliseconds(210))));
   scale.BeginAnimation(ScaleTransform.ScaleXProperty,animation,HandoffBehavior.SnapshotAndReplace);
   scale.BeginAnimation(ScaleTransform.ScaleYProperty,animation,HandoffBehavior.SnapshotAndReplace);
  }
  void Reload(){
   grid.Children.Clear();selected=0;var tiles=Materials.Tiles();var indices=Core.Draw(tiles);answer=Core.Answer(tiles.Select(t=>t.Category).ToArray(),indices);
   for(int i=0;i<9;i++){int bit=1<<i;var image=new Image{Source=Materials.Load(tiles[indices[i]].Path),Stretch=Stretch.UniformToFill,ClipToBounds=true};
    var scale=new ScaleTransform(1,1);
    var b=new Button{RenderTransform=scale,RenderTransformOrigin=new Point(0.5,0.5),Width=116,Height=116,HorizontalContentAlignment=HorizontalAlignment.Stretch,VerticalContentAlignment=VerticalAlignment.Stretch,ClipToBounds=true,Margin=new Thickness(2),Padding=new Thickness(0),BorderThickness=new Thickness(3),BorderBrush=Brushes.Transparent,Content=image};
    b.Click+=(s,e)=>{selected^=bit;b.BorderBrush=(selected&bit)!=0?Brushes.DodgerBlue:Brushes.Transparent;Bounce(scale);};grid.Children.Add(b);}
  }
 }
}
