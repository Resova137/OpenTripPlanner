import com.sun.source.tree.*;
import com.sun.source.util.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.tools.*;

/**
 * Minimal JDK Compiler Tree API call-site scanner for OTP service-date filtering analysis.
 * Usage: java TraceCalls.java <java-file-1> [<java-file-2> ...]
 */
public class TraceCalls {

  private static final Set<String> TARGET_METHODS = Set.of(
    "routes",
    "patterns",
    "ofGraphQL",
    "hasServiceDateFilter",
    "mapRanges",
    "filterPatterns",
    "filterRoutes",
    "hasServicesOnDate",
    "findPatterns",
    "getTripCalendars",
    "listServiceDates",
    "ofExclusiveEnd",
    "contains",
    "daysInPeriod",
    "buildCurrentServiceWeekPredicate"
  );

  public static void main(String[] args) throws Exception {
    if (args.length == 0) {
      System.err.println("Usage: java TraceCalls.java <file1.java> [file2.java ...]");
      System.exit(1);
    }

    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    try (StandardJavaFileManager fm = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
      List<File> files = Arrays.stream(args).map(File::new).toList();
      Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(files);
      JavacTask task = (JavacTask) compiler.getTask(null, fm, null, List.of("-proc:none"), null, units);
      Trees trees = Trees.instance(task);

      for (CompilationUnitTree cu : task.parse()) {
        LineMap lines = cu.getLineMap();
        String fileName = new File(cu.getSourceFile().getName()).getName();

        new TreePathScanner<Void, Void>() {
          @Override
          public Void visitMethod(MethodTree node, Void p) {
            String name = node.getName().toString();
            if (TARGET_METHODS.contains(name)) {
              long startLine = lines.getLineNumber(trees.getSourcePositions().getStartPosition(cu, node));
              System.out.printf("%s:%d  %s()%n", fileName, startLine, name);
              scanBody(cu, lines, trees, node.getBody());
              System.out.println();
            }
            return super.visitMethod(node, p);
          }
        }.scan(cu, null);
      }
    }
  }

  private static void scanBody(CompilationUnitTree cu, LineMap lines, Trees trees, BlockTree body) {
    if (body == null) {
      return;
    }
    SourcePositions pos = trees.getSourcePositions();
    new TreeScanner<Void, Void>() {
      @Override
      public Void visitMethodInvocation(MethodInvocationTree m, Void p) {
        long line = lines.getLineNumber(pos.getStartPosition(cu, m));
        String expr = formatCall(m.getMethodSelect());
        if (expr != null && isInteresting(expr)) {
          System.out.printf("  L%-4d %s()%n", line, expr);
        }
        return super.visitMethodInvocation(m, p);
      }

      @Override
      public Void visitMemberReference(MemberReferenceTree r, Void p) {
        long line = lines.getLineNumber(pos.getStartPosition(cu, r));
        System.out.printf("  L%-4d %s [method reference]%n", line, r);
        return super.visitMemberReference(r, p);
      }

      @Override
      public Void visitNewClass(NewClassTree n, Void p) {
        long line = lines.getLineNumber(pos.getStartPosition(cu, n));
        String type = n.getIdentifier().toString();
        if (type.contains("PatternByServiceDatesFilter") || type.contains("GraphQLQueryTypeRoutesArgs") || type.contains("InvalidInputException")) {
          System.out.printf("  L%-4d new %s(...)%n", line, type);
        }
        return super.visitNewClass(n, p);
      }
    }.scan(body, null);
  }

  private static String formatCall(ExpressionTree select) {
    String raw = select.toString();
    if (raw.contains("\n") || raw.length() > 72) {
      if (select instanceof MemberSelectTree ms) {
        return "... ." + ms.getIdentifier();
      }
      return null;
    }
    return raw;
  }

  private static boolean isInteresting(String expr) {
    return expr.contains("ServiceDate")
      || expr.contains("PatternByDateFilterUtil")
      || expr.contains("filterRoutes")
      || expr.contains("filterPatterns")
      || expr.contains("findPatterns")
      || expr.contains("TripCalendars")
      || expr.contains("listServiceDates")
      || expr.contains("serviceDatesByServiceId")
      || expr.contains("LocalDateRange")
      || expr.contains("scheduledTripsAsStream")
      || expr.contains("getPatternsForRoute")
      || expr.contains("getServiceDatesForTrip")
      || expr.contains("anyMatch")
      || expr.contains("isUnbounded")
      || expr.contains("isAfter")
      || expr.contains("isBefore")
      || expr.contains("between")
      || expr.contains("listRoutes")
      || expr.contains("getGraphQLIds");
  }
}
