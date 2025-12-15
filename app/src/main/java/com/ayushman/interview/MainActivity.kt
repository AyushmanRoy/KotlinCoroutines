package com.ayushman.interview.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import java.io.IOException
import kotlin.system.measureTimeMillis

// ============================================================================
// SEALED CLASS = Type-safe container for results (like having specific boxes)
// DESIGN PATTERN: Union Type / Discriminated Union
// TIME COMPLEXITY: O(1) to create, O(1) to access
// SPACE COMPLEXITY: O(data_size)
// WHY: Forces developers to handle all cases (Success/Error/Loading)
// ============================================================================
sealed class ApiResult<out T> {
    // SUCCESS BOX: Contains actual data (like successful API response)
    data class Success<T>(val data: T) : ApiResult<T>()

    // ERROR BOX: Contains exception details (like network error)
    data class Error(val exception: Throwable) : ApiResult<Nothing>()

    // LOADING BOX: Indicates work in progress
    object Loading : ApiResult<Nothing>()
}

// ============================================================================
// INTERFACE = Contract/Promise (like a menu - "I promise to serve these dishes")
// DESIGN PATTERN: Dependency Injection + Interface Segregation
// TIME COMPLEXITY: O(1) to call
// SPACE COMPLEXITY: O(1)
// WHY: Allows swapping implementations (Mock for testing, Real for production)
// ============================================================================
interface ApiService {
    // suspend = pause here, don't block the thread (Coroutine concept)
    suspend fun fetchData(query: String): String
    suspend fun fetchUserData(userId: Int): String
    suspend fun fetchProductList(): List<String>
}

// ============================================================================
// MOCK IMPLEMENTATION = Fake API service for testing without real network
// DESIGN PATTERN: Mock Object / Dependency Injection
// TIME COMPLEXITY: O(1) setup
// SPACE COMPLEXITY: O(1)
// WHY: Simulate API behavior without actual network calls (fast testing)
// ============================================================================
class MockApiService : ApiService {
    // Implements the contract from ApiService interface

    override suspend fun fetchData(query: String): String {
        // delay(2000) = Pause for 2 seconds (simulates network latency)
        // Coroutine suspends here, thread is FREE for other work!
        delay(2000)

        // INPUT VALIDATION: Check if query is empty
        if (query.isEmpty()) throw IOException("Invalid query")

        // Return fake response
        return "Response: $query"
    }

    override suspend fun fetchUserData(userId: Int): String {
        delay(1500) // Simulate 1.5 second API call
        return "User Data: $userId"
    }

    override suspend fun fetchProductList(): List<String> {
        delay(2000)
        return listOf("P1", "P2", "P3", "P4", "P5")
    }
}

// ============================================================================
// LRU CACHE = "Least Recently Used" Cache using HashMap + Doubly-Linked List
// DESIGN PATTERN: Caching Strategy + Data Structure Optimization
// TIME COMPLEXITY: get() = O(1), put() = O(1), evict = O(1)
// SPACE COMPLEXITY: O(capacity) - Fixed memory usage
//
// HOW IT WORKS:
// 1. HashMap: Fast lookup by key (O(1))
// 2. Doubly-Linked List: Fast insertion/deletion (O(1))
// 3. Head = Most recently used, Tail = Least recently used
//
// EXAMPLE:
// Capacity = 3
// put("a", 1): [a]
// put("b", 2): [b → a]
// put("c", 3): [c → b → a]
// get("a"):    [a → c → b]  (a moved to front)
// put("d", 4): [d → a → c]  (b evicted, least recently used)
// ============================================================================
class LRUCache<K, V>(private val capacity: Int) {
    // Node = Building block of doubly-linked list
    // key = identifier, value = actual data
    // prev/next = pointers to previous/next nodes
    private data class Node<K, V>(
        val key: K,
        var value: V,
        var prev: Node<K, V>? = null,  // Pointer to previous node
        var next: Node<K, V>? = null   // Pointer to next node
    )

    // HashMap for O(1) key lookup
    // Example: cache["userId:123"] returns Node instantly
    private val cache = mutableMapOf<K, Node<K, V>>()

    // Sentinel nodes: Special nodes that don't hold real data
    // head.next points to most recently used
    // tail.prev points to least recently used
    @Suppress("UNCHECKED_CAST")
    private val head = Node<K, V>(null as K, null as V)
    @Suppress("UNCHECKED_CAST")
    private val tail = Node<K, V>(null as K, null as V)

    init {
        // Connect sentinel nodes: head ← → ... ← → tail
        head.next = tail
        tail.prev = head
    }

    // GET OPERATION: O(1) time complexity
    // Step 1: Look up in HashMap: O(1)
    // Step 2: Move to head (mark as recently used): O(1)
    // Step 3: Return value: O(1)
    @Synchronized  // Thread-safe: only one thread at a time
    fun get(key: K): V? {
        // Step 1: Check if key exists in HashMap
        val node = cache[key] ?: return null  // Not found = return null

        // Step 2: Move to head (mark as most recently used)
        moveToHead(node)

        // Step 3: Return the value
        return node.value
    }

    // PUT OPERATION: O(1) time complexity
    // Step 1: Check if key exists: O(1)
    // Step 2: Insert or update: O(1)
    // Step 3: Evict if needed: O(1)
    @Synchronized  // Thread-safe
    fun put(key: K, value: V) {
        // If key already exists, update it
        if (cache.containsKey(key)) {
            cache[key]?.apply {
                this.value = value  // Update value
                moveToHead(this)    // Mark as most recently used
            }
            return
        }

        // If cache is full, remove least recently used (tail)
        if (cache.size >= capacity) {
            removeTail()  // Remove node at tail (O(1))
        }

        // Create new node and add to head (most recent)
        val node = Node(key, value)
        addToHead(node)  // O(1)
        cache[key] = node  // Add to HashMap (O(1))
    }

    // HELPER: Move node to head (mark as most recently used)
    // Time: O(1) - just pointer updates, no copying
    private fun moveToHead(node: Node<K, V>) {
        removeNode(node)  // Remove from current position: O(1)
        addToHead(node)   // Add to head: O(1)
    }

    // HELPER: Add node to head (after sentinel head node)
    // Time: O(1) - just 4 pointer assignments
    private fun addToHead(node: Node<K, V>) {
        node.prev = head           // Point to head
        node.next = head.next      // Point to old head.next
        head.next?.prev = node     // Old head.next points back to new node
        head.next = node           // Head points to new node
    }

    // HELPER: Remove node from linked list
    // Time: O(1) - just 2 pointer assignments
    private fun removeNode(node: Node<K, V>) {
        node.prev?.next = node.next  // Skip this node going forward
        node.next?.prev = node.prev  // Skip this node going backward
    }

    // HELPER: Remove tail node (least recently used)
    // Time: O(1) - just pointer + HashMap delete
    private fun removeTail() {
        tail.prev?.let { node ->
            removeNode(node)         // Remove from linked list: O(1)
            cache.remove(node.key)   // Remove from HashMap: O(1)
        }
    }
}

// ============================================================================
// REPOSITORY INTERFACE = Contract for data operations
// DESIGN PATTERN: Repository Pattern (Single Source of Truth for data)
// TIME COMPLEXITY: Depends on implementation
// SPACE COMPLEXITY: Depends on implementation
// WHY: Centralizes data logic, easy to test, easy to change data source
// ============================================================================
interface DataRepository {
    // Promise to provide this function
    suspend fun getData(query: String): ApiResult<String>
}

// ============================================================================
// REPOSITORY IMPLEMENTATION = Actual data fetching logic
// DESIGN PATTERN: Repository + Multi-Level Caching Strategy
// TIME COMPLEXITY:
//   - Best case (cache hit): O(1) ≈ 1ms
//   - Worst case (API call): O(network_time) ≈ 300ms
// SPACE COMPLEXITY: O(cache_capacity) = O(10) in this case
//
// FLOW:
// 1. Check cache (O(1)): If found, return instantly
// 2. Call API (O(network)): If cache miss, fetch from API
// 3. Update cache (O(1)): Store result for future requests
// 4. Return result: Send back to caller
//
// EXAMPLE (1000 requests):
// - 700 cache hits × 1ms = 700ms
// - 300 API calls × 300ms = 90,000ms
// - Total: 90,700ms (with 70% cache hit rate)
// - Without cache: 1000 × 300ms = 300,000ms
// - SAVINGS: 70% faster! ⚡
// ============================================================================
class DataRepositoryImpl(
    private val apiService: ApiService,  // Where to fetch data from
    private val cache: LRUCache<String, String> = LRUCache(10)  // Where to store recent data
) : DataRepository {

    override suspend fun getData(query: String): ApiResult<String> =
    // withContext(Dispatchers.IO) = Run on IO thread pool (not main thread)
        // Why? Main thread must stay responsive for UI
        withContext(Dispatchers.IO) {
            try {
                // STEP 1: Check cache (O(1) time)
                // "Did we already fetch this query recently?"
                cache.get(query)?.let { cachedResult ->
                    // Cache hit! Return immediately (< 1ms)
                    return@withContext ApiResult.Success(cachedResult)
                }

                // STEP 2: Cache miss - fetch from API
                // Call interface method (which is really MockApiService.fetchData)
                val result = apiService.fetchData(query)

                // STEP 3: Update cache (O(1) time)
                // "Remember this result for next time"
                cache.put(query, result)

                // STEP 4: Return success
                ApiResult.Success(result)

            } catch (e: IOException) {
                // Network error (no internet, server down, etc.)
                ApiResult.Error(e)
            } catch (e: Exception) {
                // Other errors (parsing, validation, etc.)
                ApiResult.Error(e)
            }
        }
}

// ============================================================================
// EXPONENTIAL BACKOFF = Retry strategy with growing delays
// DESIGN PATTERN: Resilience Pattern / Fault Tolerance
// TIME COMPLEXITY: O(attempts) iterations
// SPACE COMPLEXITY: O(1) - just variables
//
// HOW IT WORKS:
// Attempt 1: API fails → Wait 1000ms
// Attempt 2: API fails → Wait 2000ms (doubled)
// Attempt 3: API succeeds → Return result
//
// WHY EXPONENTIAL?
// - Short delay (1s): Fast retry for transient failures (network hiccup)
// - Growing delay (2s, 4s): Gives server time to recover
// - Avoids "thundering herd": If 1000 clients all retry at same time,
//   server gets 1000 requests and crashes. With backoff, requests
//   spread out over time and server can handle them.
//
// TOTAL TIME:
// - Best case: 1st attempt succeeds = 0ms
// - Worst case: All 3 fail = 1000 + 2000 + 4000 = 7000ms max
// ============================================================================
suspend fun <T> retryWithExponentialBackoff(
    times: Int = 3,           // How many retries (default: 3)
    initialDelay: Long = 1000,  // First delay: 1 second
    maxDelay: Long = 10000,     // Never wait more than 10 seconds
    factor: Double = 2.0,       // Multiply delay by 2 each time
    block: suspend () -> T      // The function to retry
): T {
    var currentDelay = initialDelay  // Start with 1000ms
    var lastException: Exception? = null

    repeat(times) { attempt ->
        try {
            // Try the function
            return block()  // If succeeds, return immediately

        } catch (e: IOException) {
            // Save the error
            lastException = e

            // If not last attempt, wait and retry
            if (attempt < times - 1) {
                delay(currentDelay)  // Wait (coroutine pauses, thread free)
                // Double the delay for next attempt
                currentDelay = (currentDelay * factor).toLong().coerceAtMost(maxDelay)
                // coerceAtMost = don't exceed maxDelay
            }
        }
    }

    // All attempts failed, throw error
    throw lastException ?: IOException("Retries failed")
}

// ============================================================================
// BUILDER PATTERN = Build complex objects step-by-step
// DESIGN PATTERN: Builder Pattern / Fluent Interface
// TIME COMPLEXITY: O(1) per method call
// SPACE COMPLEXITY: O(1) - just store properties
//
// WHY USE BUILDER?
// Instead of: NetworkRequest("url", 30000, 3, headers, auth, ...)
// Use: NetworkRequestBuilder()
//         .setUrl("url")
//         .setTimeout(30000)
//         .setRetries(3)
//         .build()
//
// BENEFITS:
// - Readable: Clear what each value means
// - Flexible: Add new properties easily
// - Chainable: Method returns 'this' so you can chain
// ============================================================================
class NetworkRequestBuilder {
    // Store properties (private = can't access directly)
    private var url: String = ""
    private var timeout: Long = 30000
    private var retries: Int = 3

    // Setter methods that return 'this' for chaining
    // apply = update this object and return this object
    fun setUrl(url: String) = apply { this.url = url }
    fun setTimeout(timeout: Long) = apply { this.timeout = timeout }
    fun setRetries(retries: Int) = apply { this.retries = retries }

    // Final step: Build the actual object with all properties
    fun build() = NetworkRequest(url, timeout, retries)
}

// The final object (immutable = can't change after created)
data class NetworkRequest(val url: String, val timeout: Long, val retries: Int)

// ============================================================================
// SINGLETON PATTERN = Only ONE instance of this class exists
// DESIGN PATTERN: Singleton / Global Instance
// TIME COMPLEXITY: O(1) to create (lazy), O(1) to access
// SPACE COMPLEXITY: O(1) - just one instance
//
// WHY SINGLETON?
// - One source of truth: All code uses same instance
// - Memory efficient: Only one object in memory
// - Thread-safe: Kotlin 'object' keyword handles synchronization
//
// EXAMPLE:
// object Database {
//     fun connect() { ... }
// }
// Database.connect()  // Always same Database instance
// ============================================================================
object ApiServiceSingleton : ApiService {
    // In Kotlin, 'object' = thread-safe singleton automatically
    // Only one instance created, lazily on first use

    override suspend fun fetchData(query: String): String {
        delay(2000)
        return "Singleton: $query"
    }

    override suspend fun fetchUserData(userId: Int): String {
        delay(1500)
        return "Singleton User: $userId"
    }

    override suspend fun fetchProductList(): List<String> {
        delay(2000)
        return listOf("S1", "S2", "S3")
    }
}

// ============================================================================
// MAIN ACTIVITY = Android entry point
// DESIGN PATTERN: MVVM (Model-View-ViewModel)
// TIME COMPLEXITY: O(1) initialization
// SPACE COMPLEXITY: O(1) (plus UI components)
// ============================================================================
class MainActivity : ComponentActivity() {
    // Called when app starts
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // DEPENDENCY INJECTION: Create instances here, pass to UI
        // This makes code testable: can inject mock objects for testing
        val apiService: ApiService = MockApiService()
        val cache = LRUCache<String, String>(5)
        val repository = DataRepositoryImpl(apiService, cache)

        // setContent = Set UI content using Compose
        setContent {
            // MaterialTheme = Google's design system colors/fonts
            MaterialTheme {
                // Surface = Background container
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    // Pass repository to UI composable
                    CoroutinesDemoScreen(repository, cache)
                }
            }
        }
    }
}

// ============================================================================
// COMPOSABLE = UI component (reusable, reactive)
// DESIGN PATTERN: Reactive Programming / State-driven UI
// TIME COMPLEXITY: Recompose = O(1) for state change
// SPACE COMPLEXITY: O(1) per state variable
// ============================================================================
@Composable
fun CoroutinesDemoScreen(
    repository: DataRepositoryImpl,
    cache: LRUCache<String, String>
) {
    // output = mutable state variable
    // When changed, UI recomposes (rebuilds) automatically
    var output by remember { mutableStateOf("🚀 Click a test button to run coroutines...\n\n") }

    // rememberCoroutineScope = Get scope to launch coroutines from UI
    // This scope is tied to Composable lifecycle
    val scope = rememberCoroutineScope()

    // Column = Vertical layout container
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Title text
        Text(
            text = "Kotlin Coroutines Interview Demo",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // ============================================================================
        // TEST 1: BASIC COROUTINE (sequential, single API call)
        // Pattern: launch { ... } = Fire & forget
        // Time: 2000ms (sequential)
        // ============================================================================
        Button(
            onClick = {
                // scope.launch = Start coroutine in UI scope
                // This doesn't block the UI thread
                scope.launch {
                    output += "⏳ TEST 1: Basic API Call (2s delay)\n"

                    // measureTimeMillis = Measure how long block takes
                    val time = measureTimeMillis {
                        // Call repository (which checks cache, then API)
                        when (val result = repository.getData("kotlin")) {
                            is ApiResult.Success -> output += "✅ Result: ${result.data}\n"
                            is ApiResult.Error -> output += "❌ Error: ${result.exception.message}\n"
                            is ApiResult.Loading -> output += "Loading...\n"
                        }
                    }
                    output += "⏱️ Time: ${time}ms\n\n"
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Text("TEST 1: Basic API Call")
        }

        // ============================================================================
        // TEST 2: CONCURRENT ASYNC/AWAIT
        // Pattern: async { ... } = Get result later with await()
        // Time: 2000ms (concurrent, not 4000ms!)
        // WHY FASTER?
        // - Sequential: d1 waits 2s + d2 waits 2s = 4s total
        // - Concurrent: d1 and d2 run together = 2s total
        // - 50% faster! Because coroutines don't block threads
        // ============================================================================
        Button(
            onClick = {
                scope.launch {
                    output += "⏳ TEST 2: Concurrent API Calls (async/await)\n"
                    val time = measureTimeMillis {
                        // async = Start task, return Deferred (promise of future result)
                        // Both tasks start IMMEDIATELY, run concurrently
                        val d1 = async { repository.getData("user1") }  // Start task 1
                        val d2 = async { repository.getData("user2") }  // Start task 2

                        // await() = Block until result is ready
                        // But both are already running!
                        when (val r1 = d1.await()) {
                            is ApiResult.Success -> output += "✅ User1: ${r1.data}\n"
                            is ApiResult.Error -> output += "❌ User1 error: ${r1.exception.message}\n"
                            is ApiResult.Loading -> {}
                        }
                        when (val r2 = d2.await()) {
                            is ApiResult.Success -> output += "✅ User2: ${r2.data}\n"
                            is ApiResult.Error -> output += "❌ User2 error: ${r2.exception.message}\n"
                            is ApiResult.Loading -> {}
                        }
                    }
                    output += "⏱️ Concurrent time: ${time}ms\n\n"
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Text("TEST 2: Async/Await Parallel")
        }

        // ============================================================================
        // TEST 3: LRU CACHE BEHAVIOR
        // Pattern: Direct cache operations
        // Time: O(1) per operation
        // Shows: Cache hit on key1 after accessing it
        // ============================================================================
        Button(
            onClick = {
                scope.launch {
                    output += "⏳ TEST 3: LRU Cache\n"
                    cache.put("key1", "value1")  // Add to cache: O(1)
                    cache.put("key2", "value2")  // Add to cache: O(1)
                    cache.put("key3", "value3")  // Add to cache: O(1)

                    output += "✅ Cache hit key1: ${cache.get("key1")}\n"  // Get: O(1)

                    // Now cache is full (capacity 5 or 3?)
                    cache.put("key4", "value4")  // Add: O(1), evict LRU: O(1)

                    output += "ℹ️ After inserting key4, one old key is evicted.\n"
                    output += "ℹ️ Which key? The Least Recently Used (accessed least recently)\n\n"
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Text("TEST 3: LRU Cache O(1)")
        }

        // ============================================================================
        // TEST 4: EXPONENTIAL BACKOFF RETRY
        // Pattern: retryWithExponentialBackoff { ... }
        // Time: 1st attempt (instant) + 1000ms wait + 2nd attempt (succeeds)
        // Shows: Retry logic with growing delays
        // ============================================================================
        Button(
            onClick = {
                scope.launch {
                    output += "⏳ TEST 4: Retry with Exponential Backoff\n"
                    try {
                        // Retry up to 2 times with 500ms initial delay
                        val result = retryWithExponentialBackoff(times = 2, initialDelay = 500) {
                            repository.getData("retry_query")
                        }
                        output += "✅ Retry succeeded: $result\n\n"
                    } catch (e: Exception) {
                        output += "❌ Retry failed: ${e.message}\n\n"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Text("TEST 4: Retry Pattern")
        }

        // Spacer = Empty space
        Spacer(modifier = Modifier.height(16.dp))

        // Display output from tests
        Text(
            text = output,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
