using System;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Windows.Forms;

// 单文件便携启动桩：把内嵌的 zip（应用镜像 + Java 运行时）解压到
// %LOCALAPPDATA%\CraftLauncher\app-<版本>，然后拉起 CraftLauncher.exe。
// 只在首次或版本变化时解压，之后直接启动；不写注册表、不创建快捷方式。
internal static class LaunchStub
{
    // 打包脚本会把它替换成实际版本号。
    private const string Version = "0.8.1";

    [STAThread]
    private static void Main()
    {
        try
        {
            Cursor.Current = Cursors.WaitCursor;
            string root = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "CraftLauncher");
            string target = Path.Combine(root, "app-" + Version);
            string exe = Path.Combine(target, "CraftLauncher", "CraftLauncher.exe");

            if (!File.Exists(exe))
            {
                Extract(target);
            }
            Cursor.Current = Cursors.Default;

            if (!File.Exists(exe))
            {
                MessageBox.Show("解压后找不到 CraftLauncher.exe，请重新下载。", "Craft Launcher",
                    MessageBoxButtons.OK, MessageBoxIcon.Error);
                return;
            }

            ProcessStartInfo info = new ProcessStartInfo(exe);
            info.WorkingDirectory = Path.GetDirectoryName(exe);
            info.UseShellExecute = false;
            Process.Start(info);
        }
        catch (Exception ex)
        {
            Cursor.Current = Cursors.Default;
            MessageBox.Show("启动失败：" + ex.Message, "Craft Launcher",
                MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }

    /// 把内嵌 zip 解压到目标目录（先解到临时目录再整体改名，避免半成品）。
    private static void Extract(string target)
    {
        string temporary = target + ".tmp-" + Guid.NewGuid().ToString("N");
        Directory.CreateDirectory(temporary);
        using (Stream stream = Assembly.GetExecutingAssembly().GetManifestResourceStream("payload.zip"))
        {
            if (stream == null)
            {
                throw new InvalidOperationException("安装包损坏：未找到内置数据。");
            }
            using (ZipArchive archive = new ZipArchive(stream, ZipArchiveMode.Read))
            {
                archive.ExtractToDirectory(temporary);
            }
        }

        Directory.CreateDirectory(Path.GetDirectoryName(target));
        if (Directory.Exists(target))
        {
            Directory.Delete(target, true);
        }
        Directory.Move(temporary, target);
    }
}
