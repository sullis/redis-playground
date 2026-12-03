package io.github.sullis.playground.redis;

import java.lang.reflect.Field;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import redis.clients.jedis.Jedis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * The parts of {@link RedisReplication#close()} that only a failure reaches: a client that will not
 * close and a container that will not stop. A passing run takes neither path, and a real server
 * cannot be made to take them on demand, so none of the cases here starts a container.
 */
public class RedisReplicationTest {
  /**
   * A client that will not close must not keep the containers from being stopped -- a leaked
   * container outlives the JVM.
   */
  @Test
  void aClientThatFailsToCloseStillLetsTheContainersStop() throws Exception {
    RedisReplication servers = RedisReplication.withReplicas(0);
    ThrowingClient client = unconstructed(ThrowingClient.class);
    RecordingContainer container = new RecordingContainer(false);
    clients(servers).add(client);
    containers(servers).add(container);

    assertThatCode(servers::close).doesNotThrowAnyException();

    assertThat(client.closeAttempted).isTrue();
    assertThat(container.stopAttempted).isTrue();
  }

  /**
   * One container that will not stop is logged, not thrown, and the rest are still stopped: the
   * teardown must neither mask the test nor strand the other nodes.
   */
  @Test
  void aContainerThatFailsToStopDoesNotStopTheTeardownEarly() throws Exception {
    RedisReplication servers = RedisReplication.withReplicas(0);
    RecordingContainer first = new RecordingContainer(false);
    RecordingContainer failing = new RecordingContainer(true);
    List<GenericContainer<?>> containers = containers(servers);
    // Stopped last-to-first, so the failing one is reached before the first one.
    containers.add(first);
    containers.add(failing);

    assertThatCode(servers::close).doesNotThrowAnyException();

    assertThat(failing.stopAttempted).isTrue();
    assertThat(first.stopAttempted).isTrue();
  }

  /** The fixture's final client list, edited rather than replaced. */
  @SuppressWarnings("unchecked")
  private static List<Jedis> clients(final RedisReplication servers)
      throws ReflectiveOperationException {
    Field f = RedisReplication.class.getDeclaredField("clients");
    f.setAccessible(true);
    return (List<Jedis>) f.get(servers);
  }

  /** The fixture's final container list, edited rather than replaced. */
  @SuppressWarnings("unchecked")
  private static List<GenericContainer<?>> containers(final RedisReplication servers)
      throws ReflectiveOperationException {
    Field f = RedisReplication.class.getDeclaredField("containers");
    f.setAccessible(true);
    return (List<GenericContainer<?>>) f.get(servers);
  }

  /**
   * An instance whose constructor never ran: nothing here needs a connection, and a Jedis that
   * was never connected is not the thing under test.
   */
  private static <T> T unconstructed(final Class<T> type) throws ReflectiveOperationException {
    // By name, because a compile-time reference to sun.misc.Unsafe is a -Werror warning.
    Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
    Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
    theUnsafe.setAccessible(true);
    Object unsafe = theUnsafe.get(null);
    return type.cast(
        unsafeClass.getMethod("allocateInstance", Class.class).invoke(unsafe, type));
  }

  private static final class ThrowingClient extends Jedis {
    private volatile boolean closeAttempted;

    private ThrowingClient() {
      super("localhost", 6379);
    }

    @Override
    public void close() {
      closeAttempted = true;
      throw new IllegalStateException("will not close");
    }
  }

  private static final class RecordingContainer extends GenericContainer<RecordingContainer> {
    private final boolean failing;
    private volatile boolean stopAttempted;

    private RecordingContainer(final boolean failing) {
      super(RedisImage.DEFAULT_REDIS_IMAGE);
      this.failing = failing;
    }

    @Override
    public void stop() {
      stopAttempted = true;
      if (failing) {
        throw new IllegalStateException("will not stop");
      }
    }
  }
}
