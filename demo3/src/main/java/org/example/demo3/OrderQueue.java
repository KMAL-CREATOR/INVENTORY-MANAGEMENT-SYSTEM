package org.example.demo3;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

public class OrderQueue {
    private final Queue<Order> queue = new LinkedList<>();

    public void enqueue(Order order) {
        if (order != null) {
            queue.offer(order);
        }
    }

    public Order dequeue() {
        return queue.poll();
    }

    public Order peek() {
        return queue.peek();
    }

    public boolean isEmpty() {
        return queue.isEmpty();
    }

    public int size() {
        return queue.size();
    }

    public void clear() {
        queue.clear();
    }

    public List<Order> getAll() {
        return new ArrayList<>(queue);
    }
}
