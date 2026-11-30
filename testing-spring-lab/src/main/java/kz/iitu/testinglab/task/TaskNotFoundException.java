package kz.iitu.testinglab.task;

/** Clear not-found result of the service; the web layer maps it to 404. */
public class TaskNotFoundException extends RuntimeException {

    private final long taskId;

    public TaskNotFoundException(long taskId) {
        super("Task " + taskId + " was not found");
        this.taskId = taskId;
    }

    public long getTaskId() {
        return taskId;
    }
}
