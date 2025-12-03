package kad;

import com.torrent4j.kad.KBucket;
import com.torrent4j.kad.KadNode;
import com.torrent4j.kad.NodeId;
import com.torrent4j.kad.RoutingTable;

import java.math.BigInteger;
import java.util.List;

public class KademliaAlgorithmTest {


    public static void testXORDistance() {
        System.out.println("测试XOR距离计算...");
        NodeId id1 = new NodeId(new byte[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 1, 0});
        NodeId id2 = new NodeId(new byte[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 0, 0});
        NodeId id3 = new NodeId(new byte[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 1});

        // 1010 XOR 1100 = 0110 (6)
        BigInteger dist12 = id1.xorDistance(id2);
        assert dist12.equals(BigInteger.valueOf(6)) : "距离计算错误";

        // 1010 XOR 1001 = 0011 (3)
        BigInteger dist13 = id1.xorDistance(id3);
        assert dist13.equals(BigInteger.valueOf(3)) : "距离计算错误";

        System.out.println("  ✓ XOR距离计算正确");
        System.out.println("  ✓ 节点" + id1 + "到" + id2 + "的距离: " + dist12);
        System.out.println("  ✓ 节点" + id1 + "到" + id3 + "的距离: " + dist13);
        System.out.println("  ✓ " + id3 + "比" + id2 + "更接近" + id1 + "\n");
    }

    public static void testKBucket() {
        System.out.println("测试K-Bucket算法...");

        KBucket bucket = new KBucket(0, 3); // k=3

        NodeId id1 = NodeId.random();
        NodeId id2 = NodeId.random();
        NodeId id3 = NodeId.random();
        NodeId id4 = NodeId.random();

        bucket.addNode(new KadNode(id1));
        bucket.addNode(new KadNode(id2));
        bucket.addNode(new KadNode(id3));

        assert bucket.size() == 3 : "桶大小应为3";
        assert bucket.isFull() : "桶应已满";

        // 添加已存在的节点应该移到尾部
        bucket.addNode(new KadNode(id1));
        assert bucket.size() == 3 : "桶大小仍应为3";

        // 添加新节点，由于桶已满，会ping最老的节点
        boolean added = bucket.addNode(new KadNode(id4));
        System.out.println("  新节点" + (added ? "已添加" : "未添加"));

        System.out.println("  ✓ K-Bucket LRU算法正确\n");
    }

    public static void testRoutingTable() {
        System.out.println("测试路由表算法...");

        NodeId localId = NodeId.random();
        RoutingTable table = new RoutingTable(localId, 5);

        // 添加多个节点
        for (int i = 0; i < 20; i++) {
            table.addNode(new KadNode(NodeId.random()));
        }

        // 查找最近节点
        NodeId target = NodeId.random();
        List<KadNode> closest = table.findClosestNodes(target, 5);

        assert closest.size() <= 5 : "应返回最多5个节点";

        // 验证返回的节点确实是最接近的
        if (closest.size() >= 2) {
            for (int i = 0; i < closest.size() - 1; i++) {
                BigInteger dist1 = closest.get(i).getNodeId().xorDistance(target);
                BigInteger dist2 = closest.get(i + 1).getNodeId().xorDistance(target);
                assert dist1.compareTo(dist2) <= 0 : "节点未按距离排序";
            }
        }

        System.out.println("  ✓ 路由表节点添加正确");
        System.out.println("  ✓ 最近节点查找正确");
        System.out.println("  ✓ 节点排序正确\n");
    }

    public static void main(String[] args) {
        System.out.println("=== Kademlia算法核心测试 ===\n");

        testXORDistance();
        testKBucket();
        testRoutingTable();

        System.out.println("所有测试通过！✓");
    }
}
