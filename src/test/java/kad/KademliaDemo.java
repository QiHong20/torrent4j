package kad;

import com.torrent4j.kad.KadNode;
import com.torrent4j.kad.NodeId;
import com.torrent4j.kad.RoutingTable;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

public class KademliaDemo {
    public static void main(String[] args) {
        System.out.println("=== Kademlia算法演示 ===\n");

        // 创建本地节点
        NodeId localId = NodeId.random();
        RoutingTable routingTable = new RoutingTable(localId, 20);

        System.out.println("本地节点ID: " + localId);
        System.out.println("K值: " + 20 + "\n");

        // 生成并添加一些随机节点
        System.out.println("=== 生成100个随机节点加入路由表 ===");
        for (int i = 0; i < 100; i++) {
            NodeId randomId = NodeId.random();
            routingTable.addNode(new KadNode(randomId));
        }

        Map<String, Object> stats = routingTable.getStats();
        System.out.println("路由表统计:");
        System.out.println("  - 总节点数: " + stats.get("totalNodes"));
        System.out.println("  - 非空桶数: " + stats.get("nonEmptyBuckets") + "/160\n");

        // 演示查找最近节点
        System.out.println("=== 查找最近节点演示 ===");
        NodeId target = NodeId.random();
        System.out.println("目标节点ID: " + target);

        List<KadNode> closestNodes = routingTable.findClosestNodes(target, 5);

        System.out.println("\n找到的最近" + 20 + "个节点:");
        for (int i = 0; i < Math.min(5, closestNodes.size()); i++) {
            KadNode node = closestNodes.get(i);
            BigInteger distance = node.getNodeId().xorDistance(target);
            System.out.printf("  %d. %s (距离: %s)%n",
                    i + 1, node, distance.toString(16));
        }

        if (closestNodes.size() > 5) {
            System.out.println("  ... 还有" + (closestNodes.size() - 5) + "个节点");
        }

        // 演示桶分布
        System.out.println("\n=== 路由表桶分布 ===");
        for (int i = 0; i < 10; i++) { // 只显示前10个桶
            List<KadNode> bucketNodes = routingTable.getBucketNodes(i);
            if (!bucketNodes.isEmpty()) {
                System.out.printf("桶[%3d]: %d个节点%n", i, bucketNodes.size());
            }
        }

        // 演示XOR距离计算
        System.out.println("\n=== XOR距离计算演示 ===");
        NodeId node1 = NodeId.random();
        NodeId node2 = NodeId.random();
        NodeId node3 = NodeId.random();

        System.out.println("节点1: " + node1);
        System.out.println("节点2: " + node2);
        System.out.println("节点3: " + node3);

        BigInteger dist12 = node1.xorDistance(node2);
        BigInteger dist13 = node1.xorDistance(node3);

        System.out.println("\n节点1到节点2的距离: " + dist12.toString(16));
        System.out.println("节点1到节点3的距离: " + dist13.toString(16));

        if (dist12.compareTo(dist13) < 0) {
            System.out.println("节点2比节点3更接近节点1");
        } else {
            System.out.println("节点3比节点2更接近节点1");
        }
    }
}
