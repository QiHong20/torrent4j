package com.torrent4j.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@NoArgsConstructor
@Data
public class TorrentFile {
    public List<String> path;
    public long length;
    public String name;

    public TorrentFile(String name, long length) {
        this.path = List.of(name);
        this.length = length;
        this.name = name;
    }

    public TorrentFile(List<String> path, long length) {
        this.path = path;
        this.length = length;
        this.name = path.isEmpty() ? "" : path.get(path.size() - 1);
    }


    public String getFullPath() {
        return String.join("/", path);
    }

    @Override
    public String toString() {
        return String.format("TorrentFile{path='%s', size=%d}", getFullPath(), length);
    }

}
