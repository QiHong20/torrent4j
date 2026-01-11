package com.torrent4j.model;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.enums.ConnectionRole;
import com.torrent4j.utils.NetUtils;
import lombok.Getter;

public class UtPexNode {
    @Getter
    private final byte[] ipBytes;

    @Getter
    private final byte[] portBytes;
    @Getter
    private final byte flag;

    public UtPexNode(byte[] ipBytes, byte[] portBytes, byte flag) {
        this.ipBytes = ipBytes;
        this.portBytes = portBytes;
        this.flag = flag;
    }

    public UtPexNode(Peer peer) {
        this.ipBytes = NetUtils.parseIpToBytes(peer.getIp());
        this.portBytes = NetUtils.parsePortToBytes(peer.getPort());
        byte flag = 0;
        if (peer.getPeerMessageEncryption() != null || peer.getMetadataExtendInfo().getE() > 0) {
            flag |= 0x01;
        }
        if (peer.isSeed()) {
            flag |= 0x02;
        }
        if (peer.getConnectionMode() == ConnectionMode.UTP) {
            flag |= 0x04;
        }

        //TODO 0x08 ut_holepunch
        if (peer.getRole() == ConnectionRole.CLIENT) {
            flag |= 0x10;
        }


        this.flag = flag;

    }

    public boolean isIpv4() {
        return NetUtils.isIpv4(ipBytes);
    }

    public boolean isIpv6() {
        return NetUtils.isIpv6(ipBytes);
    }

    public String getIpPort() {
        return NetUtils.convertIpPort(ipBytes, portBytes);
    }
}
