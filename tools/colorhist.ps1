param(
    [string]$Path,
    [int]$X0 = 0,
    [int]$Y0 = 0,
    [int]$X1 = 1080,
    [int]$Y1 = 2340,
    [int]$Top = 10
)

Add-Type -AssemblyName System.Drawing

$code = @'
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;

public static class ColorHist {
    public static string Hist(string path, int x0, int y0, int x1, int y1, int top) {
        using (Bitmap bmp = new Bitmap(path)) {
            BitmapData data = bmp.LockBits(new Rectangle(0, 0, bmp.Width, bmp.Height),
                ImageLockMode.ReadOnly, PixelFormat.Format32bppArgb);
            int stride = data.Stride;
            byte[] buf = new byte[stride * bmp.Height];
            Marshal.Copy(data.Scan0, buf, 0, buf.Length);
            bmp.UnlockBits(data);

            if (x1 > bmp.Width) x1 = bmp.Width;
            if (y1 > bmp.Height) y1 = bmp.Height;

            Dictionary<int, int> map = new Dictionary<int, int>();
            for (int y = y0; y < y1; y++) {
                int row = y * stride;
                for (int x = x0; x < x1; x++) {
                    int o = row + x * 4;
                    int key = (buf[o + 2] << 16) | (buf[o + 1] << 8) | buf[o];
                    int n;
                    map.TryGetValue(key, out n);
                    map[key] = n + 1;
                }
            }

            List<KeyValuePair<int, int>> list = new List<KeyValuePair<int, int>>(map);
            list.Sort(delegate(KeyValuePair<int, int> a, KeyValuePair<int, int> b) {
                return b.Value.CompareTo(a.Value);
            });

            System.Text.StringBuilder sb = new System.Text.StringBuilder();
            int total = (x1 - x0) * (y1 - y0);
            sb.AppendLine("region " + x0 + "," + y0 + " -> " + x1 + "," + y1 + "  px " + total);
            for (int i = 0; i < top && i < list.Count; i++) {
                int key = list[i].Key;
                int r = (key >> 16) & 0xFF, g = (key >> 8) & 0xFF, b = key & 0xFF;
                sb.AppendLine("#" + r.ToString("X2") + g.ToString("X2") + b.ToString("X2")
                    + "  rgb(" + r + "," + g + "," + b + ")  " + list[i].Value + " px");
            }
            return sb.ToString();
        }
    }
}
'@

Add-Type -TypeDefinition $code -ReferencedAssemblies System.Drawing
[ColorHist]::Hist($Path, $X0, $Y0, $X1, $Y1, $Top)
