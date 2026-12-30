import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

// Run with java tools/Landscapes.java from the project root.
class Landscapes {
    static final String[] names = ("overworld creative underwater nether end menu disc custom endcity cave village forest desert junglelake wheat cherrynight palegarden").split(" ");
    static final String[] palettes = {
        "214581 ffc682 337986 132b45", "408ddb fff0b2 66a063 165561", "072242 16c1b4 096279 041933",
        "481644 ff772a ae3033 280e23", "170c35 d39fee 633d91 1c1436", "5a376e ffb967 bd5041 401d3c",
        "522961 ff977e c25083 351837", "6856a0 ffc0b6 c66390 402754", "23174d c381f0 614392 171639",
        "082838 66e0c3 227060 0d2630", "434587 ffc180 8d5859 352649", "246780 ffde9c 44805b 092f38",
        "c95355 ffd074 d07443 602837", "0a778c f5e478 22876c 083545", "3877a0 ffe48a d79736 644133",
        "17163f cb7bd0 763e81 190e2c", "4f5c77 f6d6c3 797e88 242437"
    };
    static int blend(int a,int b,double t) {
        int n=0;
        for(int s=0;s<24;s+=8) n|=(int)(((a>>s)&255)*(1-t)+((b>>s)&255)*t)<<s;
        return n;
    }
    static void rect(Graphics g,int x,int y,int w,int h,int color) {
        g.setColor(new Color(color)); g.fillRect(x,y,w,h);
    }
    public static void main(String[] args) throws Exception {
        for(int i=0;i<names.length;i++) {
            var rng=new Random(145+i);
            var im=new BufferedImage(320,180,BufferedImage.TYPE_INT_RGB);
            var g=im.createGraphics();
            int[] p=java.util.Arrays.stream(palettes[i].split(" ")).mapToInt(s->Integer.parseInt(s,16)).toArray();
            int sun=188+rng.nextInt(72);
            for(int y=0;y<180;y++) rect(g,0,y,320,1,blend(p[0],p[1],Math.min(1,y/104.0)));
            for(int n=0;n<100;n++) rect(g,rng.nextInt(320),rng.nextInt(67),1,1,blend(p[0],0xffffff,rng.nextDouble()));
            for(int y=-14;y<=14;y++){
                int w=(int)Math.sqrt(210-y*y);
                rect(g,sun-w,60+y,2*w,1,blend(p[1],0xffffff,.72));
            }
            for(int n=0;n<30;n++){
                int y=rng.nextInt(76);
                rect(g,rng.nextInt(300),y,8+rng.nextInt(52),1+rng.nextInt(3),blend(p[0],p[1],.22+y/110.0));
            }
            for(int layer=0;layer<4;layer++){
                double phase=rng.nextDouble()*7, drift=0;
                int col=blend(p[2],p[3],layer*.3);
                if(layer==0) col=blend(col,p[1],.52);
                for(int x=0;x<320;x+=2){
                    drift=.91*drift+rng.nextInt(5)-2;
                    int y=(int)(87+layer*14+14*Math.sin(x*.025+phase)+6*Math.cos(x*.06)+drift);
                    rect(g,x,y,2,180,col);
                    if(layer==2 && (i==8||i==10) && rng.nextInt(12)==0){
                        int h=(i==8?30:8)+rng.nextInt(18);
                        rect(g,x,y-h,11,h+8,col);
                        rect(g,x-2,y-h-2,15,3,p[3]);
                        for(int z=5;z<h;z+=7) rect(g,x+3,y-h+z,2,3,p[1]);
                    }
                    if(layer>=2 && i!=12 && i!=14 && rng.nextInt(9)==0){
                        int size=6+rng.nextInt(20);
                        rect(g,x,y-size,3,size+3,col);
                        for(int z=0;z<6;z++)rect(g,x-6+rng.nextInt(8),y-size+rng.nextInt(10)-6,9,7,col);
                    }
                }
            }
            if(i==0||i==3||i==13||i==6||i==14||i==12){
                for(int y=129;y<180;y++){
                    rect(g,0,y,320,1,blend(p[2],p[3],(y-129)/60.0));
                    for(int n=0;n<9;n++){
                        int x=rng.nextInt(320);
                        rect(g,x,y,rng.nextInt(18),1,blend(p[2],p[1],Math.abs(x-sun)<24?.92:.22));
                    }
                }
            }
            g.dispose();
            ImageIO.write(im,"png",new File("src/main/resources/assets/nowplaying/bg/"+names[i]+".png"));
        }
    }
}
