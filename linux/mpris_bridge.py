#!/usr/bin/env python3
"""可选 MPRIS 桥：把 /api/state 的播放状态推到 D-Bus 的 org.mpris.MediaPlayer2。

需要 python3-dbus / python3-gi；模块不可用时不报错、只打印一次提示并退出，
桌面媒体控制随之保持系统默认（不会伪造一个假的 MPRIS 服务）。
"""
import sys, time, urllib.request, json

URL = "http://127.0.0.1:18732/api/state"

try:
    import dbus
    import dbus.service
    from dbus.mainloop.glib import DBusGMainLoop
    from gi.repository import GLib
except Exception as e:
    print("MPRIS 桥未启用：缺少 python3-dbus / python3-gi（%s）" % e)
    sys.exit(0)

DBusGMainLoop(set_as_default=True)
BUS = dbus.SessionBus()


class Mpris(dbus.service.Object):
    def __init__(self):
        bus_name = dbus.service.BusName("org.mpris.MediaPlayer2.novabeat", bus=BUS)
        super().__init__(bus_name, "/org/mpris/MediaPlayer2")
        self.props = {
            "Metadata": dbus.Dictionary({
                "mpris:trackid": dbus.ObjectPath("/org/mpris/MediaPlayer2/Track/0"),
                "xesam:title": "", "xesam:artist": dbus.Array([""], signature="s"),
                "mpris:length": dbus.Int64(0),
            }, signature="sv"),
            "PlaybackStatus": "Stopped",
            "Position": dbus.Int64(0),
            "CanGoNext": True, "CanGoPrevious": True,
            "CanPlay": True, "CanPause": True, "CanSeek": True,
            "Identity": "NovaBeat Linux",
        }

    @dbus.service.method("org.freedesktop.DBus.Properties")
    def Get(self, interface, prop):
        return self.props.get(prop)

    @dbus.service.method("org.freedesktop.DBus.Properties")
    def GetAll(self, interface):
        return dbus.Dictionary(self.props, signature="sv")

    @dbus.service.method("org.freedesktop.DBus.Properties")
    def Set(self, interface, prop, value):
        pass

    @dbus.service.method("org.mpris.MediaPlayer2.Player")
    def Play(self): pass

    @dbus.service.method("org.mpris.MediaPlayer2.Player")
    def Pause(self): pass

    @dbus.service.method("org.mpris.MediaPlayer2.Player")
    def PlayPause(self): pass

    @dbus.service.method("org.mpris.MediaPlayer2.Player")
    def Next(self): pass

    @dbus.service.method("org.mpris.MediaPlayer2.Player")
    def Previous(self): pass

    @dbus.service.signal("org.freedesktop.DBus.Properties", signature="sa{sv}as")
    def PropertiesChanged(self, interface, changed, invalidated): pass


obj = Mpris()
loop = GLib.MainLoop()


def poll():
    try:
        with urllib.request.urlopen(URL, timeout=2) as r:
            s = json.load(r)
        title = s.get("title", "") or ""
        artist = s.get("artist", "") or ""
        status = "Playing" if s.get("playing") else ("Paused" if title else "Stopped")
        meta = dbus.Dictionary({
            "mpris:trackid": dbus.ObjectPath("/org/mpris/MediaPlayer2/Track/0"),
            "xesam:title": title,
            "xesam:artist": dbus.Array([artist], signature="s"),
            "mpris:length": dbus.Int64(s.get("durationMs", 0) * 1000),
        }, signature="sv")
        changed = dbus.Dictionary({
            "Metadata": meta, "PlaybackStatus": status,
            "Position": dbus.Int64(s.get("positionMs", 0) * 1000),
        }, signature="sv")
        obj.props.update({"Metadata": meta, "PlaybackStatus": status,
                          "Position": dbus.Int64(s.get("positionMs", 0) * 1000)})
        obj.PropertiesChanged("org.mpris.MediaPlayer2.Player", changed, [])
    except Exception:
        pass
    return True


GLib.timeout_add(1000, poll)
try:
    loop.run()
except KeyboardInterrupt:
    pass
