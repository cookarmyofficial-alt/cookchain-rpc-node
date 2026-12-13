using System;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Windows.Forms;

class Setup {
    static readonly string root = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"CookchainSolo");
    static readonly string app = Path.Combine(root,"app-1.1.1");
    static readonly string shortcut = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs),"Cookchain Solo Miner.lnk");
    [STAThread] static int Main(string[] args) {
        try {
            if (!Environment.Is64BitOperatingSystem) throw new Exception("Windows x64 is required.");
            bool test = args.Length == 2 && args[0] == "--test-extract";
            if (!test && MessageBox.Show("Install Cookchain Solo Miner 1.1.1 for your Windows user?\n\nOne CPU worker. Start manually from the Start menu. Mining requires a public reward address, confirmation. Sponsored mode pays your gas.", "Cookchain Solo Miner Setup", MessageBoxButtons.OKCancel)!=DialogResult.OK) return 0;
            string dest = test ? Path.GetFullPath(args[1]) : app;
            Directory.CreateDirectory(dest);
            using (var stream = Assembly.GetExecutingAssembly().GetManifestResourceStream("miner.zip"))
            using (var zip = new ZipArchive(stream, ZipArchiveMode.Read)) {
                foreach (var e in zip.Entries) {
                    if (e.FullName != Path.GetFileName(e.FullName)) throw new InvalidDataException("Invalid package path.");
                    string p = Path.Combine(dest,e.FullName);
                    using(var input=e.Open()) using(var output=File.Create(p)) input.CopyTo(output);
                }
            }
            if (test) return 0;
            dynamic shell=Activator.CreateInstance(Type.GetTypeFromProgID("WScript.Shell"));
            dynamic link=shell.CreateShortcut(shortcut);
            link.TargetPath=Path.Combine(app,"Start Miner.cmd"); link.WorkingDirectory=app; link.Save();
            MessageBox.Show("Installed. Open Cookchain Solo Miner from Start.\n\nTo remove it, run Uninstall.cmd in "+app+". Your wallet is kept separately.","Cookchain Solo Miner");
            return 0;
        } catch(Exception e) {
            if(args.Length==0) MessageBox.Show(e.Message,"Cookchain Solo Miner Setup");return 1;
        }
    }
}
