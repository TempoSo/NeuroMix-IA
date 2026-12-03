param([string]$Path)

Add-Type -AssemblyName System.Drawing

$code = @'
using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;

public static class ColorScan {
    public static string Scan(string path) {
        using (Bitmap bmp = new Bitmap(path)) {
            Rectangle rect = new Rectangle(0, 0, bmp.Width, bmp.Height);
            BitmapData data = bmp.LockBits(rect, ImageLockMode.ReadOnly, PixelFormat.Format32bppArgb);
            int stride = data.Stride;
            byte[] buf = new byte[stride * bmp.Height];
            Marshal.Copy(data.Scan0, buf, 0, buf.Length);
            bmp.UnlockBits(data);

            string[] names = { "GROOVE", "DROP", "BUILD", "BREAK", "INTRO", "OUTRO" };
            int[][] targets = new int[][] {
                new int[] { 63, 182, 139 },
                new int[] { 226, 87, 76 },
                new int[] { 232, 184, 75 },
                new int[] { 74, 143, 224 },
                new int[] { 120, 138, 156 },
                new int[] { 107, 114, 128 }
            };
            int[] counts = new int[names.Length];
            int[] minY = new int[names.Length];
            int[] maxY = new int[names.Length];
            for (int i = 0; i < names.Length; i++) { minY[i] = -1; maxY[i] = -1; }

            for (int y = 0; y < bmp.Height; y++) {
                int row = y * stride;
                for (int x = 0; x < bmp.Width; x++) {
                    int o = row + x * 4;
                    int b = buf[o], g = buf[o + 1], r = buf[o + 2];
                    for (int i = 0; i < targets.Length; i++) {
                        int[] t = targets[i];
                        int dr = r - t[0], dg = g - t[1], db = b - t[2];
                        if (dr >= -2 && dr <= 2 && dg >= -2 && dg <= 2 && db >= -2 && db <= 2) {
                            counts[i]++;
                            if (minY[i] < 0) minY[i] = y;
                            maxY[i] = y;
                        }
                    }
                }
            }

            System.Text.StringBuilder sb = new System.Text.StringBuilder();
            for (int i = 0; i < names.Length; i++) {
                sb.AppendLine(names[i] + ": " + counts[i] + " px, y " + minY[i] + ".." + maxY[i]);
            }
            return sb.ToString();
        }
    }
}
'@

Add-Type -TypeDefinition $code -ReferencedAssemblies System.Drawing
[ColorScan]::Scan($Path)
