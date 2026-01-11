package com.torrent4j.utils;

import com.torrent4j.model.PeerHandshakeMessageDecode;
import com.torrent4j.model.PexMessageItem;
import com.torrent4j.utils.bencode.BEncodeElement;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import io.netty.buffer.ByteBuf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class PeerMessageDecode {
    /**
     * 解析Pex消息
     * https://www.bittorrent.org/beps/bep_0011.html
     */
    public static List<PexMessageItem> decodePexMessage(byte[] data) {
        BEncodeElement decode = BEncodeParser.decode(data);
        // 参考资料 https://www.bittorrent.org/beps/bep_0011.html
        List<PexMessageItem> pexMessageItemList = new ArrayList<>();
        if (decode instanceof DictBEncodeElement pexMap) {

            //ipv4 添加
            if (pexMap.containsKey("added")) {
                byte[] addeds = BEncodeParser.getBytes(pexMap, "added");
                byte[] addFlags = null;
                //ipv4 flag
                if (pexMap.containsKey("added.f")) {
                    addFlags = BEncodeParser.getBytes(pexMap, "added.f");
                }
                if (addeds != null) {
                    for (int i = 0; i <= addeds.length - 6; i += 6) {
                        byte[] ipBytes = Arrays.copyOfRange(addeds, i, i + 4);
                        byte[] portBytes = Arrays.copyOfRange(addeds, i + 4, i + 6);
                        byte flag = 0;
                        if (addFlags != null && addFlags.length > 0) {
                            flag = addFlags[i / 6];
                        }
                        pexMessageItemList.add(new PexMessageItem(ipBytes, portBytes, false, flag));
                    }
                }


            }
            //ipv6 添加
            if (pexMap.containsKey("added6")) {
                byte[] addeds = BEncodeParser.getBytes(pexMap, "added6");
                byte[] addFlags = null;
                //ipv6 flag
                if (pexMap.containsKey("added6.f")) {
                    addFlags = BEncodeParser.getBytes(pexMap, "added6.f");

                }
                if (addeds != null) {
                    for (int i = 0; i <= addeds.length - 18; i += 18) {
                        byte[] ipBytes = Arrays.copyOfRange(addeds, i, i + 16);
                        byte[] portBytes = Arrays.copyOfRange(addeds, i + 16, i + 18);
                        byte flag = 0;
                        if (addFlags != null && addFlags.length > 0) {
                            flag = addFlags[i / 18];
                        }
                        pexMessageItemList.add(new PexMessageItem(ipBytes, portBytes, false, flag));
                    }
                }
            }


            //dropped ipv4
            if (pexMap.containsKey("dropped")) {
                byte[] dropped = BEncodeParser.getBytes(pexMap, "dropped");
                if (dropped != null) {
                    for (int i = 0; i <= dropped.length - 6; i += 6) {
                        byte[] ipBytes = Arrays.copyOfRange(dropped, i, i + 4);
                        byte[] portBytes = Arrays.copyOfRange(dropped, i + 4, i + 6);
                        pexMessageItemList.add(new PexMessageItem(ipBytes, portBytes, true, (byte) 0));
                    }
                }
            }
            //dropped ipv6
            if (pexMap.containsKey("dropped6")) {
                byte[] dropped6 = BEncodeParser.getBytes(pexMap, "dropped6");
//                for (int i = 0; i <= addeds.length - 18; i += 18) {
//                    byte[] ipBytes = Arrays.copyOfRange(addeds, i, i + 16);
//                    byte[] portBytes = Arrays.copyOfRange(addeds, i + 16, i + 18);
//                    pexMessageItemList.add(new PexMessageItem(ipBytes, portBytes, true, (byte) 0));
//                }
            }

        }
        return pexMessageItemList;


    }

    public static PeerHandshakeMessageDecode decodeHandshakeMessage(ByteBuf buf) {
        // 读取协议长度
        int protocolLength = buf.readByte() & 0xFF;


        // 读取协议字符串
        byte[] protocolBytes = new byte[19];
        buf.readBytes(protocolBytes);

        // 读取保留字
        byte[] extensionBytes = new byte[8];
        buf.readBytes(extensionBytes);

        // 读取对方的info hash (20字节)
        byte[] theirInfoHash = new byte[20];
        buf.readBytes(theirInfoHash);


        // 读取对方的peer id (20字节)
        byte[] theirPeerId = new byte[20];
        buf.readBytes(theirPeerId);


        return new PeerHandshakeMessageDecode(protocolLength, protocolBytes, extensionBytes, theirInfoHash, theirPeerId);
    }
}
