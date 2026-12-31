package top.csituka.youzaiworldcore.client.netmusic;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;

/** 歌手资料仅在本机使用。服务端歌曲仍只需同步原来的歌手展示名。 */
record MusicArtist(long id, String name, String portrait, int songs, int albums) {
    private static final LinkedHashMap<Long, List<MusicArtist>> CREDITS = new LinkedHashMap<>(256, .75f, true);

    record Profile(MusicArtist artist, String description, List<MusicTrack> hits) {}

    /** 缓存来自搜索、歌单和封面批量查询的署名，避免把同名歌手关联到其他歌曲。 */
    static synchronized void remember(long song, List<MusicArtist> artists) {
        if (song <= 0 || artists.isEmpty()) return;
        CREDITS.put(song, List.copyOf(artists));
        if (CREDITS.size() > 512) CREDITS.pollFirstEntry();
    }

    static String names(List<MusicArtist> artists) {
        return artists.stream().map(MusicArtist::name).collect(Collectors.joining("/"));
    }

    /** 优先使用歌曲 ID 对应的完整署名。同步文本可能被截断，组合名本身也可能包含斜杠。 */
    static synchronized List<MusicArtist> credits(MusicTrack song) {
        var known = CREDITS.get(song.id());
        if (known != null) return known;
        return Arrays.stream(song.artists().split("/")).map(String::strip).filter(s -> !s.isEmpty())
                .map(name -> new MusicArtist(0, name, "", -1, -1)).toList();
    }

    String counts() {
        if (songs >= 0 && albums >= 0) return songs + " 首歌曲 · " + albums + " 张专辑";
        if (songs >= 0) return songs + " 首歌曲";
        if (albums >= 0) return albums + " 张专辑";
        return "歌手";
    }
}
