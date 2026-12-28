"""Light Visual: кладёт визуал в папку mods и открывает официальный Minecraft Launcher.

Файлы самой игры скачивает официальный лаунчер при запуске, нужен аккаунт с лицензией.
"""
from __future__ import annotations

import json
import os
import queue
import shutil
import subprocess
import sys
import threading
import traceback
import urllib.error
import urllib.parse
import urllib.request
import webbrowser
from pathlib import Path

MC_VERSION = "1.21.11"
FABRIC_API_PAGE = "https://modrinth.com/mod/fabric-api"
MOJANG_PROFILE = "https://api.mojang.com/users/profiles/minecraft/{}"
STORE_APP = "shell:AppsFolder\\Microsoft.4297127D64EC6_8wekyb3d8bbwe!Minecraft"


def appdata() -> Path:
    return Path(os.environ.get("APPDATA") or Path.home())


def mc_dir() -> Path:
    return appdata() / ".minecraft"


def game_dir() -> Path:
    # Папка игры из настроек: мод кладётся в её подпапку mods.
    return Path(load_config().get("game_dir") or mc_dir())


def mods_dir() -> Path:
    return game_dir() / "mods"


def config_file() -> Path:
    return appdata() / "LightVisual" / "config.json"


def load_config() -> dict:
    try:
        return json.loads(config_file().read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return {}


def save_config(**changes: object) -> None:
    data = load_config()
    data.update(changes)
    config_file().parent.mkdir(parents=True, exist_ok=True)
    config_file().write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def bundled_mod() -> Path | None:
    # В exe PyInstaller распаковывает файлы в sys._MEIPASS, при обычном запуске ищем рядом со скриптом.
    base = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))
    jar = base / "neon.jar"
    return jar if jar.is_file() else None


def install_mod() -> tuple[bool, str]:
    src = bundled_mod()
    if src is None:
        return False, "В этой сборке нет мода. Собери exe через GitHub Actions."
    try:
        mods = mods_dir()
        mods.mkdir(parents=True, exist_ok=True)
        for old in mods.glob("NeonSkins*.jar"):
            old.unlink()
        shutil.copy2(src, mods / "NeonSkins.jar")
    except OSError:
        return False, "Не получилось записать мод. Закрой Minecraft и попробуй ещё раз."
    return True, "Визуал установлен в папку mods."


def fabric_installed() -> bool:
    versions = mc_dir() / "versions"
    return versions.is_dir() and any(
        p.name.startswith("fabric-loader-") and p.name.endswith("-" + MC_VERSION)
        for p in versions.iterdir()
    )


def fabric_api_installed() -> bool:
    mods = mods_dir()
    return mods.is_dir() and any(mods.glob("fabric-api*.jar"))


def apply_settings() -> str:
    """Пишет память и папку игры в профиль Fabric официального лаунчера."""
    path = mc_dir() / "launcher_profiles.json"
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        found = [p for p in data.get("profiles", {}).values()
                 if str(p.get("lastVersionId", "")).startswith("fabric-loader-")
                 and str(p.get("lastVersionId", "")).endswith("-" + MC_VERSION)]
        if not found:
            return "Профиль Fabric не найден. Сначала установи Fabric."
        ram = int(load_config().get("ram", 4))
        for profile in found:
            # Меняем только объём памяти, остальные аргументы Java сохраняем.
            args = [a for a in str(profile.get("javaArgs", "")).split() if not a.startswith("-Xmx")
                    and not a.startswith("-Xms")]
            profile["javaArgs"] = " ".join([f"-Xmx{ram}G", *args])
            profile["gameDir"] = str(game_dir())
        shutil.copy2(path, path.with_name(path.name + ".bak"))
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    except (OSError, ValueError):
        return "Не получилось изменить профиль. Запусти Minecraft Launcher один раз и закрой."
    return f"Настройки применены: {ram} ГБ памяти."


def fetch(url: str) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": "LightVisual"})
    with urllib.request.urlopen(request, timeout=60) as r:
        return r.read()


def install_fabric() -> str:
    """Ставит Fabric для MC_VERSION; Fabric API и мод кладёт в выбранную папку игры."""
    profiles = mc_dir() / "launcher_profiles.json"
    if not profiles.is_file():
        return "Сначала запусти Minecraft Launcher один раз и закрой его."
    try:
        base = f"https://meta.fabricmc.net/v2/versions/loader/{MC_VERSION}"
        loaders = json.loads(fetch(base))
        loader = next((x for x in loaders if x["loader"].get("stable")), loaders[0])["loader"]["version"]
        version = json.loads(fetch(f"{base}/{loader}/profile/json"))
        # Описание версии лаунчер ищет только в .minecraft, оно весит несколько КБ.
        target = mc_dir() / "versions" / version["id"]
        target.mkdir(parents=True, exist_ok=True)
        (target / (version["id"] + ".json")).write_text(json.dumps(version), encoding="utf-8")

        query = urllib.parse.urlencode({"game_versions": json.dumps([MC_VERSION]),
                                        "loaders": json.dumps(["fabric"])})
        newest = json.loads(fetch(f"https://api.modrinth.com/v2/project/fabric-api/version?{query}"))[0]
        file = next((f for f in newest["files"] if f.get("primary")), newest["files"][0])
        content = fetch(file["url"])
        mods = mods_dir()
        mods.mkdir(parents=True, exist_ok=True)
        for old in mods.glob("fabric-api*.jar"):
            old.unlink()
        (mods / file["filename"]).write_bytes(content)

        data = json.loads(profiles.read_text(encoding="utf-8"))
        data.setdefault("profiles", {})["light-visual"] = {
            "name": "Light Visual", "type": "custom",
            "lastVersionId": version["id"], "gameDir": str(game_dir())}
        profiles.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    except (OSError, ValueError, KeyError, IndexError):
        return "Не получилось скачать или записать Fabric. Проверь интернет и место на диске."
    applied = apply_settings()
    if not applied.startswith("Настройки применены"):
        return applied
    ok, message = install_mod()
    return "Fabric, Fabric API и визуал установлены." if ok else message


def find_launcher() -> Path | None:
    candidates = []
    if load_config().get("launcher"):
        candidates.append(Path(load_config()["launcher"]))
    for var in ("ProgramFiles(x86)", "ProgramFiles"):
        if os.environ.get(var):
            candidates.append(Path(os.environ[var]) / "Minecraft Launcher" / "MinecraftLauncher.exe")
    return next((p for p in candidates if p.is_file()), None)


def start_launcher() -> bool:
    exe = find_launcher()
    if exe is not None:
        subprocess.Popen([str(exe)])
        return True
    if sys.platform == "win32":
        # Версия из Microsoft Store лежит не в Program Files, открываем её через оболочку Windows.
        subprocess.Popen(["explorer.exe", STORE_APP])
        return True
    return False


def check_nick(nick: str) -> str:
    nick = nick.strip()
    if not nick:
        return "Введи ник"
    try:
        with urllib.request.urlopen(MOJANG_PROFILE.format(urllib.parse.quote(nick)), timeout=8) as r:
            body = r.read()
    except urllib.error.HTTPError as e:
        return f"Mojang ответил ошибкой {e.code}, попробуй позже"
    except OSError:
        return "Нет связи с серверами Mojang"
    if not body:
        return "Аккаунта с таким ником нет"
    try:
        return f"Аккаунт найден: {json.loads(body)['name']}"
    except (ValueError, KeyError):
        return "Mojang ответил непонятно"


def open_mods_folder() -> None:
    folder = mods_dir()
    folder.mkdir(parents=True, exist_ok=True)
    if sys.platform == "win32":
        os.startfile(str(folder))
    else:
        subprocess.Popen(["xdg-open", str(folder)])


def run_in_background(work, done, root) -> None:
    # Сетевой запрос идёт в отдельном потоке, окно не зависает. Результат отдаём в главный поток.
    results: queue.Queue = queue.Queue()

    def job() -> None:
        try:
            results.put(work())
        except Exception as exc:
            results.put(f"Ошибка: {exc}")

    def poll() -> None:
        try:
            done(results.get_nowait())
        except queue.Empty:
            root.after(100, poll)

    threading.Thread(target=job, daemon=True).start()
    poll()


def run_gui() -> None:
    import tkinter as tk
    from tkinter import filedialog

    BG, SIDE, CARD, HOVER = "#16181e", "#20232b", "#262931", "#353944"
    ACCENT, TEXT, GREY = "#e8922e", "#f2f3f7", "#a9adb8"
    UI = ("Segoe UI", 10)

    root = tk.Tk()
    root.title("Light Visual")
    root.geometry("560x380")
    root.resizable(False, False)
    root.configure(bg=BG)

    status = tk.StringVar(value="Готово")

    def say(text: str) -> None:
        status.set(text)

    tk.Label(root, textvariable=status, bg=SIDE, fg=GREY, anchor="w", font=("Segoe UI", 9),
             padx=12, pady=5).pack(side="bottom", fill="x")

    side = tk.Frame(root, bg=SIDE, width=150)
    side.pack(side="left", fill="y")
    side.pack_propagate(False)
    body = tk.Frame(root, bg=BG)
    body.pack(side="left", fill="both", expand=True, padx=18, pady=16)

    def button(parent, text, command, accent=False):
        bg, fg = (ACCENT, BG) if accent else (CARD, TEXT)
        return tk.Button(parent, text=text, command=command, bg=bg, fg=fg,
                         activebackground="#f0a040" if accent else HOVER, activeforeground=fg,
                         relief="flat", bd=0, font=UI, padx=12, pady=7, cursor="hand2")

    pages: dict = {}
    tabs: dict = {}

    def show(name: str) -> None:
        pages[name].tkraise()
        for n, tab in tabs.items():
            tab.configure(fg=ACCENT if n == name else GREY)

    tk.Label(side, text="LIGHT VISUAL", bg=SIDE, fg=ACCENT,
             font=("Segoe UI", 12, "bold")).pack(pady=(18, 14))
    for name in ("Персонаж", "Визуал", "Настройки"):
        tabs[name] = tk.Button(side, text=name, command=lambda n=name: show(n), bg=SIDE, fg=GREY,
                               activebackground=SIDE, activeforeground=ACCENT, relief="flat", bd=0,
                               font=("Segoe UI", 11), anchor="w", padx=14, pady=4, cursor="hand2")
        tabs[name].pack(fill="x", padx=8, pady=3)

    # Страница «Персонаж»
    nick = tk.StringVar(value=load_config().get("nick", ""))
    result = tk.StringVar(value="")

    def check_account() -> None:
        name = nick.get()
        result.set("Проверяю...")
        run_in_background(lambda: check_nick(name), lambda text: (result.set(text), say(text)), root)

    def save_nick() -> None:
        save_config(nick=nick.get().strip())
        say("Ник сохранён")

    p1 = tk.Frame(body, bg=BG)
    pages["Персонаж"] = p1
    tk.Label(p1, text="Мой персонаж", bg=BG, fg=TEXT, font=("Segoe UI", 15, "bold")).pack(anchor="w")
    tk.Label(p1, text="Ник в Minecraft", bg=BG, fg=GREY, font=UI).pack(anchor="w", pady=(16, 4))
    tk.Entry(p1, textvariable=nick, bg=CARD, fg=TEXT, insertbackground=TEXT, relief="flat",
             font=UI).pack(fill="x", ipady=6)
    tk.Label(p1, textvariable=result, bg=BG, fg=TEXT, font=UI, wraplength=360,
             justify="left").pack(anchor="w", pady=14)
    row = tk.Frame(p1, bg=BG)
    row.pack(anchor="w")
    button(row, "Проверить аккаунт", check_account).pack(side="left")
    button(row, "Сохранить ник", save_nick).pack(side="left", padx=8)

    # Страница «Визуал»
    state = tk.StringVar(value="")

    def refresh() -> None:
        fabric = "есть" if fabric_installed() else "нет"
        api = "есть" if fabric_api_installed() else "нет"
        state.set(f"Fabric {MC_VERSION}: {fabric}     Fabric API: {api}")

    def install() -> None:
        _, msg = install_mod()
        say(msg)
        refresh()

    def play() -> None:
        ok, msg = install_mod()
        if not ok:
            say(msg)
            return
        applied = apply_settings()
        if not applied.startswith("Настройки применены") and fabric_installed():
            say(applied)
            return
        if not start_launcher():
            say("Не нашёл Minecraft Launcher. Укажи его кнопкой «Указать лаунчер».")
            return
        missing = [name for name, have in (("Fabric", fabric_installed()),
                                           ("Fabric API", fabric_api_installed())) if not have]
        say("Открываю Minecraft Launcher." + (f" Не хватает: {', '.join(missing)}." if missing else ""))
        refresh()

    def pick_launcher() -> None:
        path = filedialog.askopenfilename(title="MinecraftLauncher.exe", filetypes=[("Программа", "*.exe")])
        if path:
            save_config(launcher=path)
            say("Лаунчер сохранён")

    def setup_fabric() -> None:
        path = filedialog.askdirectory(title="Выбери диск и папку для игры")
        if not path:
            return
        chosen = Path(path)
        if chosen.name.lower() == "mods":
            chosen = chosen.parent
        # Отдельная подпапка, чтобы файлы не рассыпались по корню диска.
        if chosen.parent == chosen:
            chosen = chosen / "LightVisual"
        save_config(game_dir=str(chosen))
        folder.set(str(chosen))
        say("Скачиваю Fabric...")
        run_in_background(install_fabric, lambda text: (say(text), refresh()), root)

    p2 = tk.Frame(body, bg=BG)
    pages["Визуал"] = p2
    tk.Label(p2, text="Визуал", bg=BG, fg=TEXT, font=("Segoe UI", 15, "bold")).pack(anchor="w")
    tk.Label(p2, textvariable=state, bg=BG, fg=GREY, font=UI).pack(anchor="w", pady=(4, 12))

    grid = tk.Frame(p2, bg=BG)
    grid.pack(anchor="w")
    actions = [
        ("Установить визуал", install, False),
        ("Запустить визуал", play, True),
        ("Установить Fabric", setup_fabric, False),
        ("Fabric API", lambda: webbrowser.open(FABRIC_API_PAGE), False),
        ("Папка mods", open_mods_folder, False),
        ("Указать лаунчер", pick_launcher, False),
    ]
    for i, (text, command, accent) in enumerate(actions):
        button(grid, text, command, accent).grid(row=i // 2, column=i % 2, sticky="ew", padx=(0, 8), pady=4)
    grid.columnconfigure(0, uniform="btn")
    grid.columnconfigure(1, uniform="btn")

    tk.Label(p2, text="Файлы игры скачивает официальный Minecraft Launcher.\nНужен аккаунт с лицензией.",
             bg=BG, fg=GREY, font=("Segoe UI", 9), justify="left").pack(anchor="w", pady=(14, 0))

    # Страница «Настройки»
    folder = tk.StringVar(value=str(game_dir()))
    ram = tk.IntVar(value=int(load_config().get("ram", 4)))

    def pick_folder() -> None:
        path = filedialog.askdirectory(title="Папка игры (мод попадёт в подпапку mods)")
        if path:
            chosen = Path(path)
            if chosen.name.lower() == "mods":
                chosen = chosen.parent
            folder.set(str(chosen))

    def save_settings() -> None:
        save_config(game_dir=folder.get(), ram=ram.get())
        say(apply_settings())
        refresh()

    p3 = tk.Frame(body, bg=BG)
    pages["Настройки"] = p3
    tk.Label(p3, text="Настройки", bg=BG, fg=TEXT, font=("Segoe UI", 15, "bold")).pack(anchor="w")
    tk.Label(p3, text="Папка игры (мод будет в mods)", bg=BG, fg=GREY, font=UI).pack(anchor="w", pady=(10, 4))
    tk.Label(p3, textvariable=folder, bg=CARD, fg=TEXT, font=("Segoe UI", 9), anchor="w",
             wraplength=350, justify="left", padx=8, pady=5).pack(fill="x")
    button(p3, "Выбрать папку", pick_folder).pack(anchor="w", pady=6)
    tk.Label(p3, text="Оперативная память, ГБ", bg=BG, fg=GREY, font=UI).pack(anchor="w")
    tk.Scale(p3, from_=2, to=16, orient="horizontal", variable=ram, bg=BG, fg=TEXT, troughcolor=CARD,
             activebackground=ACCENT, highlightthickness=0, bd=0).pack(fill="x")
    button(p3, "Сохранить", save_settings, True).pack(anchor="w", pady=(8, 0))

    for page in pages.values():
        page.place(x=0, y=0, relwidth=1, relheight=1)
    refresh()
    show("Визуал")
    root.mainloop()


if __name__ == "__main__":
    try:
        run_gui()
    except Exception:
        # exe собран без консоли: ошибку пишем в файл, чтобы её можно было прислать
        log = appdata() / "LightVisual" / "error.log"
        log.parent.mkdir(parents=True, exist_ok=True)
        log.write_text(traceback.format_exc(), encoding="utf-8")
        raise
