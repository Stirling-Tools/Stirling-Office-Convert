# Warm LibreOffice worker for ConversionReport: one soffice kept running, driven over UNO, one job per stdin line:
# convert <conversion> <in> <outdir> <timeout> <result>. Writes: status, level, note, ms, cpuMs, heapMB, rssMB.
import os
import re
import subprocess
import sys
import time

import uno
from com.sun.star.beans import PropertyValue

PROFILE = "/tmp/lo-profile"
PIPE = "ocreport"
EXPORT = 0x2
PREFERRED = 0x10000000
# Same filters as the command-line route in ConversionReport.command().
FILTERS = {
    "docx": ("writer_pdf_import", "MS Word 2007 XML", "docx"),
    "pptx": ("impress_pdf_import", "Impress MS PowerPoint 2007 XML", "pptx"),
    "html": ("writer_pdf_import", "HTML (StarWriter)", "html"),
    "txt": ("writer_pdf_import", "Text (encoded)", "txt"),
    "epub": ("writer_pdf_import", "EPUB", "epub"),
    "md": ("writer_pdf_import", None, "md"),
    "svg": (None, "draw_svg_Export", "svg"),
}
PDF_EXPORT = [("com.sun.star.text.TextDocument", "writer_pdf_Export"),
              ("com.sun.star.sheet.SpreadsheetDocument", "calc_pdf_Export"),
              ("com.sun.star.presentation.PresentationDocument", "impress_pdf_Export"),
              ("com.sun.star.drawing.DrawingDocument", "draw_pdf_Export")]


def prop(name, value):
    p = PropertyValue()
    p.Name, p.Value = name, value
    return p


def start():
    subprocess.Popen(["soffice", f"-env:UserInstallation=file://{PROFILE}", "--headless", "--norestore", "--nologo",
                      "--nodefault", "--nolockcheck", f"--accept=pipe,name={PIPE};urp;"],
                     stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    local = uno.getComponentContext()
    resolver = local.ServiceManager.createInstanceWithContext("com.sun.star.bridge.UnoUrlResolver", local)
    for _ in range(240):
        try:
            ctx = resolver.resolve(f"uno:pipe,name={PIPE};urp;StarOffice.ComponentContext")
            return ctx, ctx.ServiceManager
        except Exception:
            time.sleep(0.25)
    raise SystemExit("soffice did not start")


def office_pid():
    for pid in os.listdir("/proc"):
        if pid.isdigit():
            try:
                cmd = open(f"/proc/{pid}/cmdline", "rb").read()
            except OSError:
                continue
            if b"soffice.bin" in cmd and PIPE.encode() in cmd:
                return int(pid)
    return None


def cpu_ms(pid):
    try:
        fields = open(f"/proc/{pid}/stat").read().rsplit(")", 1)[1].split()
        return (int(fields[11]) + int(fields[12])) * 1000 // os.sysconf("SC_CLK_TCK")
    except (OSError, IndexError, ValueError, TypeError):
        return 0


def reset_peak(pid):
    try:
        open(f"/proc/{pid}/clear_refs", "w").write("5")
    except (OSError, TypeError):
        pass


def peak_mb(pid):
    try:
        m = re.search(r"VmHWM:\s+(\d+) kB", open(f"/proc/{pid}/status").read())
        return round(int(m.group(1)) / 1024, 1) if m else None
    except (OSError, TypeError):
        return None


def export_filter(smgr, ctx, service, ext):
    """The export filter LibreOffice itself would pick for this document type and extension, preferred first."""
    ff = smgr.createInstanceWithContext("com.sun.star.document.FilterFactory", ctx)
    td = smgr.createInstanceWithContext("com.sun.star.document.TypeDetection", ctx)
    found = []
    for name in ff.getElementNames():
        f = {p.Name: p.Value for p in ff.getByName(name)}
        if f.get("DocumentService") != service or not f.get("Flags", 0) & EXPORT or not f.get("Type"):
            continue
        t = {p.Name: p.Value for p in td.getByName(f["Type"])} if td.hasByName(f["Type"]) else {}
        if ext in (t.get("Extensions") or ()):
            found.append((not f["Flags"] & PREFERRED, name))
    return min(found)[1] if found else None


def service_of(doc):
    for service, _ in PDF_EXPORT:
        if doc.supportsService(service):
            return service
    return None


def convert(desktop, smgr, ctx, conversion, src, out_dir):
    url = uno.systemPathToFileUrl(src)
    load = [prop("Hidden", True), prop("ReadOnly", True)]
    if conversion.startswith("pdfa-"):
        infilter, out_name = None, "pdf"
    elif conversion == "pdf":
        infilter, out_name = None, "pdf"
    else:
        infilter, _, out_name = FILTERS[conversion]
    if infilter:
        load.append(prop("FilterName", infilter))
    doc = desktop.loadComponentFromURL(url, "_blank", 0, tuple(load))
    if doc is None:
        return "refused", "could not be loaded"
    try:
        service = service_of(doc)
        store = []
        if conversion == "pdf":
            name = dict(PDF_EXPORT).get(service)
        elif conversion.startswith("pdfa-"):
            name = "draw_pdf_Export"
            data = uno.Any("[]com.sun.star.beans.PropertyValue",
                           (prop("SelectPdfVersion", int(conversion[5])),))
            store.append(prop("FilterData", data))
        else:
            name = FILTERS[conversion][1] or export_filter(smgr, ctx, service, out_name)
            if conversion == "txt":
                store.append(prop("FilterOptions", "UTF8"))
        if not name:
            return "unsupported", f"no {out_name} export for {service}"
        target = uno.systemPathToFileUrl(os.path.join(out_dir, "input." + out_name))
        uno.invoke(doc, "storeToURL", (target, tuple([prop("FilterName", name)] + store)))
        return "ok", None
    finally:
        try:
            doc.close(True)
        except Exception:
            doc.dispose()


def main():
    ctx, smgr = start()
    desktop = smgr.createInstanceWithContext("com.sun.star.frame.Desktop", ctx)
    pid = office_pid()
    for line in sys.stdin:
        job = line.rstrip("\n").split("\t")
        conversion, src, out_dir, result = job[1], job[2], job[3], job[-1]
        reset_peak(pid)
        cpu0, t0 = cpu_ms(pid), time.perf_counter()
        try:
            status, note = convert(desktop, smgr, ctx, conversion, src, out_dir)
        except Exception as e:
            name = type(e).__name__
            status = "refused" if "IOException" in name or "IllegalArgument" in name else "crash"
            note = f"{name}: {str(e)[:150]}"
            if "Disposed" in name or "RuntimeException" in name and not office_pid():
                status = "crash"
        ms = round((time.perf_counter() - t0) * 1000)
        cols = [status, "", (note or "").replace("\t", " ").replace("\n", " "), str(ms), str(cpu_ms(pid) - cpu0), "",
                "" if peak_mb(pid) is None else str(peak_mb(pid))]
        with open(result + ".tmp", "w") as f:
            f.write("\t".join(cols))
        os.replace(result + ".tmp", result)
        if status == "crash" and not office_pid():
            raise SystemExit("soffice died")


if __name__ == "__main__":
    main()
