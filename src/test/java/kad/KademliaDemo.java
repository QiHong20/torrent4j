package kad;

import com.torrent4j.kad.KadNode;
import com.torrent4j.kad.NodeId;
import com.torrent4j.kad.RoutingTable;
import lombok.extern.slf4j.Slf4j;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

@Slf4j
public class KademliaDemo {
    public static void main(String[] args) {
        log.info("=== Kademlia算法演示 ===\n");

        // 创建本地节点
        NodeId localId = NodeId.random();
        RoutingTable routingTable = new RoutingTable(localId, 20);

        log.info("本地节点ID: " + localId);
        log.info("K值: " + 20 + "\n");

        // 生成并添加一些随机节点
        log.info("=== 生成100个随机节点加入路由表 ===");
        for (int i = 0; i < 100; i++) {
            NodeId randomId = NodeId.random();
            routingTable.addNode(new KadNode(randomId));
        }

        Map<String, Object> stats = routingTable.getStats();
        log.info("路由表统计:");
        log.info("  - 总节点数: " + stats.get("totalNodes"));
        log.info("  - 非空桶数: " + stats.get("nonEmptyBuckets") + "/160\n");

        // 演示查找最近节点
        log.info("=== 查找最近节点演示 ===");
        NodeId target = NodeId.random();
        log.info("目标节点ID: " + target);

        List<KadNode> closestNodes = routingTable.findClosestNodes(target, 5);

        log.info("\n找到的最近" + 20 + "个节点:");
        for (int i = 0; i < Math.min(5, closestNodes.size()); i++) {
            KadNode node = closestNodes.get(i);
            BigInteger distance = node.getNodeId().xorDistance(target);
            System.out.printf("  %d. %s (距离: %s)%n",
                    i + 1, node, distance.toString(16));
        }

        if (closestNodes.size() > 5) {
            log.info("  ... 还有" + (closestNodes.size() - 5) + "个节点");
        }

        // 演示桶分布
        log.info("\n=== 路由表桶分布 ===");
        for (int i = 0; i < 10; i++) { // 只显示前10个桶
            List<KadNode> bucketNodes = routingTable.getBucketNodes(i);
            if (!bucketNodes.isEmpty()) {
                System.out.printf("桶[%3d]: %d个节点%n", i, bucketNodes.size());
            }
        }

        // 演示XOR距离计算
        log.info("\n=== XOR距离计算演示 ===");
        NodeId node1 = NodeId.random();
        NodeId node2 = NodeId.random();
        NodeId node3 = NodeId.random();

        log.info("节点1: " + node1);
        log.info("节点2: " + node2);
        log.info("节点3: " + node3);

        BigInteger dist12 = node1.xorDistance(node2);
        BigInteger dist13 = node1.xorDistance(node3);

        log.info("\n节点1到节点2的距离: " + dist12.toString(16));
        log.info("节点1到节点3的距离: " + dist13.toString(16));

        if (dist12.compareTo(dist13) < 0) {
            log.info("节点2比节点3更接近节点1");
        } else {
            log.info("节点3比节点2更接近节点1");
        }
    }
}
