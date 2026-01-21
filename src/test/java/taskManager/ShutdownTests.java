package taskManager;

import com.torrent4j.manager.TaskManager;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

@Slf4j
public class ShutdownTests {

    @Test
    public void testShutdown() throws InterruptedException {
        // 初始化任务管理器
        TaskManager taskManager = new TaskManager(33333);
        Thread.sleep(5000);
        log.info("shutdown taskManager");
        taskManager.shutdown();
        log.info("shutdown success");

        Thread.sleep(5000000000L);

    }

}
