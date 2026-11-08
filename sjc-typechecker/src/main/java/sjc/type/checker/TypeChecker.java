package sjc.type.checker;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.ASTVisitor;
import org.eclipse.jdt.core.dom.ArrayAccess;
import org.eclipse.jdt.core.dom.ArrayCreation;
import org.eclipse.jdt.core.dom.ArrayInitializer;
import org.eclipse.jdt.core.dom.Assignment;
import org.eclipse.jdt.core.dom.BooleanLiteral;
import org.eclipse.jdt.core.dom.ClassInstanceCreation;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.ConditionalExpression;
import org.eclipse.jdt.core.dom.DoStatement;
import org.eclipse.jdt.core.dom.Expression;
import org.eclipse.jdt.core.dom.ExpressionStatement;
import org.eclipse.jdt.core.dom.FieldAccess;
import org.eclipse.jdt.core.dom.FieldDeclaration;
import org.eclipse.jdt.core.dom.ForStatement;
import org.eclipse.jdt.core.dom.InfixExpression;
import org.eclipse.jdt.core.dom.IfStatement;
import org.eclipse.jdt.core.dom.MethodDeclaration;
import org.eclipse.jdt.core.dom.MethodInvocation;
import org.eclipse.jdt.core.dom.NullLiteral;
import org.eclipse.jdt.core.dom.NumberLiteral;
import org.eclipse.jdt.core.dom.ParenthesizedExpression;
import org.eclipse.jdt.core.dom.PostfixExpression;
import org.eclipse.jdt.core.dom.PrefixExpression;
import org.eclipse.jdt.core.dom.PrimitiveType;
import org.eclipse.jdt.core.dom.ReturnStatement;
import org.eclipse.jdt.core.dom.SimpleType;
import org.eclipse.jdt.core.dom.SingleVariableDeclaration;
import org.eclipse.jdt.core.dom.SimpleName;
import org.eclipse.jdt.core.dom.Statement;
import org.eclipse.jdt.core.dom.TypeDeclaration;
import org.eclipse.jdt.core.dom.VariableDeclarationStatement;
import org.eclipse.jdt.core.dom.WhileStatement;

import sjc.annotation.NonNull;
import sjc.annotation.NonNullElements;
import sjc.annotation.ReadOnly;
import sjc.annotation.ReadOnlyElements;
import sjc.symboltable.SymbolTable;
import sjc.type.ArrayType;
import sjc.type.BaseType;
import sjc.type.ClassType;
import sjc.type.NonPrimitiveType;
import sjc.type.NullType;
import sjc.type.Type;
import sjc.type.TypeFactory;
import sjc.util.Pair;

/**
 * This class is used to type check a StaticJava {@link CompilationUnit} with a
 * given {@link SymbolTable}.
 *
 */
public class TypeChecker {
  public static class Error extends RuntimeException {
    private static final long serialVersionUID = 5322515711212690043L;
    public final @NonNull @ReadOnly ASTNode node;
    public Error(@NonNull final ASTNode node, @NonNull final String message) {
      super(message);
      this.node = node;
    }
  }

  /** Visitor for type checking an ExtendedStaticJava compilation unit. */
  protected static class Visitor extends ASTVisitor {
    protected Map<ASTNode, Object> symbolMap;
    public Map<ASTNode, Type> resultTypeMap = new HashMap<>();
    public Map<Object, Pair<Type, List<Type>>> resultMethodTypeMap =
        new HashMap<>();
    protected TypeFactory tf;
    protected ArrayType stringArrayType;
    protected String className;
    protected Type methodReturnType, resultingType;
    protected @NonNullElements
    @ReadOnlyElements
    Map<String, TypeDeclaration> classMap;
    protected @NonNullElements
    @ReadOnlyElements
    Map<Pair<String, String>, FieldDeclaration> fieldMap;
    protected Visitor(final TypeFactory tf, final SymbolTable st) {
      this.tf = tf;
      this.symbolMap = st.symbolMap;
      this.stringArrayType =
          tf.getArrayType(tf.getClassType("java.lang.String"));
      this.classMap = st.classMap;
      this.fieldMap = st.fieldMap;
      for (final Pair<String, String> p : st.fieldMap.keySet()) {
        final FieldDeclaration fd = st.fieldMap.get(p);
        final Type t = convertType(fd, fd.getType());
        final ClassType ct = tf.getClassType(p.first);
        ct.fieldTypeMap.put(p.second, t);
      }
    }
    protected Type getResult() {
      Type t = resultingType;
      resultingType = null;
      return t;
    }
    protected void setResult(Expression n, Type t) {
      resultTypeMap.put(n, t);
      resultingType = t;
    }
    protected Type convertType(ASTNode n, Class c) {
      if (c == void.class)
        return tf.Void;
      if (c == boolean.class)
        return tf.Boolean;
      if (c == int.class)
        return tf.Int;
      if (c == String[].class)
        return stringArrayType;
      if (!c.isArray())
        return tf.getClassType(c.getName());
      return tf.getArrayType((BaseType) convertType(n, c.getComponentType()));
    }
    protected Type convertType(ASTNode n, org.eclipse.jdt.core.dom.Type t) {
      if (t instanceof PrimitiveType) {
        PrimitiveType.Code c = ((PrimitiveType) t).getPrimitiveTypeCode();
        if (c == PrimitiveType.BOOLEAN)
          return tf.Boolean;
        if (c == PrimitiveType.INT)
          return tf.Int;
        if (c == PrimitiveType.VOID)
          return tf.Void;
      }
      if (t instanceof SimpleType) {
        String s = ((SimpleType) t).getName().getFullyQualifiedName();
        if (classMap.containsKey(s))
          return tf.getClassType(s);
        if ("String".equals(s) || "java.lang.String".equals(s))
          return stringArrayType.baseType;
      }
      if (t instanceof org.eclipse.jdt.core.dom.ArrayType)
        return tf.getArrayType((BaseType) convertType(
            n, ((org.eclipse.jdt.core.dom.ArrayType) t).getElementType()));
      throw new Error(n, "Unexpected Type: '" + t + "'");
    }
    protected void dispose() {
      symbolMap = null;
      resultTypeMap = null;
      resultMethodTypeMap = null;
      tf = null;
      stringArrayType = null;
      className = null;
      methodReturnType = resultingType = null;
      classMap = null;
      fieldMap = null;
    }
    protected Method resolveMethod(
        MethodInvocation n, String c, String m, Type[] a) {
      try {
        Class[] p = new Class[a.length];
        for (int i = 0; i < a.length; i++) p[i] = convertClass(n, a[i]);
        Method r = Class.forName(c).getMethod(m, p);
        symbolMap.put(n, r);
        return r;
      } catch (Exception e) {
        throw new Error(n, "Unresolvable method \"" + c + "." + m + "\"");
      }
    }
    protected Class convertClass(ASTNode n, Type t) {
      if (t == tf.Void)
        return void.class;
      if (t == tf.Boolean)
        return boolean.class;
      if (t == tf.Int)
        return int.class;
      if (t == stringArrayType)
        return String[].class;
      if (t instanceof ClassType)
        try {
          return Class.forName(((ClassType) t).name);
        } catch (Exception e) {
        }
      throw new Error(n, "Unresolvable Type: '" + t + "'");
    }
    protected void typeCheckMethodInvocation(
        MethodInvocation n, String c, String m, Type[] a, Method d) {
      if (a.length != d.getParameterTypes().length)
        throw new Error(n,
            "Wrong number of arguments to invoke method \"" + m + "\" in \"" + n
                + "\"");
      List<Type> p = new ArrayList<>();
      for (int i = 0; i < a.length; i++) {
        Type t = convertType(n, d.getParameterTypes()[i]);
        if (!((a[i] instanceof NullType) && (t instanceof NonPrimitiveType))
            && t != a[i])
          throw new Error(
              n, "Type mismatch the " + i + " argument in \"" + n + "\"");
        p.add(t);
      }
      Type r = convertType(n, d.getReturnType());
      if (!resultMethodTypeMap.containsKey(d))
        resultMethodTypeMap.put(d, new Pair<Type, List<Type>>(r, p));
      setResult(n, r);
    }
    protected void typeCheckMethodInvocation(
        MethodInvocation n, String c, String m, Type[] a, MethodDeclaration d) {
      if (a.length != d.parameters().size())
        throw new Error(n,
            "Wrong number of arguments to invoke method \"" + m + "\" in \"" + n
                + "\"");
      for (int i = 0; i < a.length; i++)
        if (!((a[i] instanceof NullType)
                && (convertType(n, ((SingleVariableDeclaration) d.parameters()
                    .get(i)).getType()) instanceof NonPrimitiveType))
            && convertType(n,
                ((SingleVariableDeclaration) d.parameters().get(i)).getType())
            != a[i])
          throw new Error(
              n, "Type mismatch the " + i + " argument in \"" + n + "\"");
      setResult(n, convertType(n, d.getReturnType2()));
    }
    @Override
    public boolean visit(BooleanLiteral n) {
      setResult(n, tf.Boolean);
      return false;
    }
    @Override
    public boolean visit(NumberLiteral n) {
      setResult(n, tf.Int);
      return false;
    }
    @Override
    public boolean visit(ParenthesizedExpression n) {
      n.getExpression().accept(this);
      setResult(n, getResult());
      return false;
    }
    @Override
    public boolean visit(FieldDeclaration n) {
      final Type t = convertType(n, n.getType());
      resultTypeMap.put(n, t);
      for (final Object o : n.fragments()) {
        final Expression init =
            ((org.eclipse.jdt.core.dom.VariableDeclarationFragment) o)
                .getInitializer();
        if (init == null)
          continue;
        init.accept(this);
        final Type it = getResult();
        if (!(it == t
                || ((it instanceof NullType) && (t instanceof NonPrimitiveType))))
          throw new Error(n,
              "Type mismatch in \"" + o + "\": " + t + " = " + it);
      }
      return false;
    }
    @Override
    public boolean visit(MethodDeclaration n) {
      final Type returnType = convertType(n, n.getReturnType2());
      final List<Type> paramTypes = new ArrayList<>();
      for (final Object o : n.parameters()) {
        final SingleVariableDeclaration svd = (SingleVariableDeclaration) o;
        final Type t = convertType(svd, svd.getType());
        resultTypeMap.put(svd, t);
        paramTypes.add(t);
      }
      resultMethodTypeMap.put(n, new Pair<Type, List<Type>>(returnType, paramTypes));
      methodReturnType = returnType;
      if (n.getBody() != null)
        n.getBody().accept(this);
      methodReturnType = null;
      return false;
    }
    @Override
    public boolean visit(MethodInvocation n) {
      final String m = n.getName().getIdentifier();
      final Type[] a = new Type[n.arguments().size()];
      for (int i = 0; i < a.length; i++) {
        ((Expression) n.arguments().get(i)).accept(this);
        a[i] = getResult();
      }
      final Object decl = symbolMap.get(n);
      if (decl instanceof MethodDeclaration) {
        typeCheckMethodInvocation(n, className, m, a, (MethodDeclaration) decl);
        return false;
      }
      final Expression e = n.getExpression();
      if (!(e instanceof org.eclipse.jdt.core.dom.Name))
        throw new Error(n, "Unresolvable method \"" + m + "\" in \"" + n + "\"");
      final String c = ((org.eclipse.jdt.core.dom.Name) e).getFullyQualifiedName();
      final Method d = resolveMethod(n, c, m, a);
      typeCheckMethodInvocation(n, c, m, a, d);
      return false;
    }
    @Override
    public boolean visit(SimpleName n) {
      final Object decl = symbolMap.get(n);
      org.eclipse.jdt.core.dom.Type t;
      if (decl instanceof FieldDeclaration)
        t = ((FieldDeclaration) decl).getType();
      else if (decl instanceof SingleVariableDeclaration)
        t = ((SingleVariableDeclaration) decl).getType();
      else if (decl instanceof VariableDeclarationStatement)
        t = ((VariableDeclarationStatement) decl).getType();
      else
        throw new Error(n, "Unresolvable symbol \"" + n + "\"");
      setResult(n, convertType(n, t));
      return false;
    }
    @Override
    public boolean visit(TypeDeclaration n) {
      final String name = n.getName().getIdentifier();
      resultTypeMap.put(n, tf.getClassType(name));
      final String savedClassName = className;
      className = name;
      for (final FieldDeclaration fd : n.getFields())
        fd.accept(this);
      for (final MethodDeclaration md : n.getMethods())
        md.accept(this);
      className = savedClassName;
      return false;
    }
    @Override
    public boolean visit(VariableDeclarationStatement n) {
      final Type t = convertType(n, n.getType());
      resultTypeMap.put(n, t);
      for (final Object o : n.fragments()) {
        final Expression init =
            ((org.eclipse.jdt.core.dom.VariableDeclarationFragment) o)
                .getInitializer();
        if (init == null)
          continue;
        init.accept(this);
        final Type it = getResult();
        if (!(it == t
                || ((it instanceof NullType) && (t instanceof NonPrimitiveType))))
          throw new Error(n,
              "Type mismatch in \"" + o + "\": " + t + " = " + it);
      }
      return false;
    }
    @Override
    public boolean visit(Assignment n) {
      n.getLeftHandSide().accept(this);
      final Type lt = getResult();
      n.getRightHandSide().accept(this);
      final Type rt = getResult();
      if (n.getOperator() == Assignment.Operator.ASSIGN) {
        if (!(lt == rt
                || ((rt instanceof NullType) && (lt instanceof NonPrimitiveType))))
          throw new Error(n,
              "Type mismatch in \"" + n + "\": " + lt + " = " + rt);
      } else if (lt != tf.Int || rt != tf.Int) {
        throw new Error(n, "Type mismatch in \"" + n + "\": " + lt + " "
            + n.getOperator() + " " + rt);
      }
      return false;
    }
    @Override
    public boolean visit(ExpressionStatement n) {
      n.getExpression().accept(this);
      getResult();
      return false;
    }
    @Override
    public boolean visit(InfixExpression n) {
      final InfixExpression.Operator op = n.getOperator();
      final List<Expression> operands = new ArrayList<>();
      operands.add(n.getLeftOperand());
      operands.add(n.getRightOperand());
      for (final Object o : n.extendedOperands())
        operands.add((Expression) o);
      operands.get(0).accept(this);
      Type lt = getResult();
      for (int i = 1; i < operands.size(); i++) {
        operands.get(i).accept(this);
        final Type rt = getResult();
        if (op == InfixExpression.Operator.EQUALS
            || op == InfixExpression.Operator.NOT_EQUALS) {
          final boolean ok = (lt == rt && lt != tf.Void)
              || ((lt instanceof NullType) && (rt instanceof NonPrimitiveType))
              || ((rt instanceof NullType) && (lt instanceof NonPrimitiveType));
          if (!ok)
            throw new Error(n, "Type mismatch in \"" + n + "\": " + lt + " "
                + op + " " + rt);
          lt = tf.Boolean;
        } else if (op == InfixExpression.Operator.CONDITIONAL_AND
            || op == InfixExpression.Operator.CONDITIONAL_OR) {
          if (lt != tf.Boolean)
            throw new Error(n,
                "Expecting a boolean type expression as the left-hand operand of \""
                    + op + "\" in \"" + n + "\"");
          if (rt != tf.Boolean)
            throw new Error(n,
                "Expecting a boolean type expression as the right-hand operand of \""
                    + op + "\" in \"" + n + "\"");
          lt = tf.Boolean;
        } else if ((op == InfixExpression.Operator.AND
                || op == InfixExpression.Operator.OR
                || op == InfixExpression.Operator.XOR)
            && lt == tf.Boolean && rt == tf.Boolean) {
          lt = tf.Boolean;
        } else {
          if (lt != tf.Int)
            throw new Error(n,
                "Expecting an int type expression as the left-hand operand of \""
                    + op + "\" in \"" + n + "\"");
          if (rt != tf.Int)
            throw new Error(n,
                "Expecting an int type expression as the right-hand operand of \""
                    + op + "\" in \"" + n + "\"");
          if (op == InfixExpression.Operator.LESS
              || op == InfixExpression.Operator.GREATER
              || op == InfixExpression.Operator.LESS_EQUALS
              || op == InfixExpression.Operator.GREATER_EQUALS)
            lt = tf.Boolean;
          else
            lt = tf.Int;
        }
      }
      setResult(n, lt);
      return false;
    }
    @Override
    public boolean visit(PrefixExpression n) {
      n.getOperand().accept(this);
      final Type t = getResult();
      if (n.getOperator() == PrefixExpression.Operator.NOT) {
        if (t != tf.Boolean)
          throw new Error(n,
              "Expecting a boolean type expression as the operand of \""
                  + n.getOperator() + "\" in \"" + n + "\"");
        setResult(n, tf.Boolean);
      } else {
        if (t != tf.Int)
          throw new Error(n,
              "Expecting an int type expression as the operand of \""
                  + n.getOperator() + "\" in \"" + n + "\"");
        setResult(n, tf.Int);
      }
      return false;
    }
    @Override
    public boolean visit(ReturnStatement n) {
      final Expression e = n.getExpression();
      if (methodReturnType == tf.Void) {
        if (e != null)
          throw new Error(n, "Unexpected return's expression in \"" + n + "\"");
        return false;
      }
      if (e == null)
        throw new Error(n, "Expecting " + methodReturnType
            + " return expression in \"" + n + "\"");
      e.accept(this);
      final Type t = getResult();
      if (!(t == methodReturnType
              || ((t instanceof NullType)
                  && (methodReturnType instanceof NonPrimitiveType))))
        throw new Error(n, "Expecting " + methodReturnType
            + " return expression in \"" + n + "\"");
      return false;
    }
    @Override
    public boolean visit(IfStatement n) {
      n.getExpression().accept(this);
      if (getResult() != tf.Boolean)
        throw new Error(n,
            "Expecting a boolean type expression as the condition of an if-statement: \""
                + n.getExpression() + "\"");
      n.getThenStatement().accept(this);
      if (n.getElseStatement() != null)
        n.getElseStatement().accept(this);
      return false;
    }
    @Override
    public boolean visit(WhileStatement n) {
      n.getExpression().accept(this);
      if (getResult() != tf.Boolean)
        throw new Error(n,
            "Expecting a boolean type expression as the condition of a while-statement: \""
                + n.getExpression() + "\"");
      n.getBody().accept(this);
      return false;
    }

    @Override
    public boolean visit(final ArrayAccess node) {
      node.getArray().accept(this);
      final Type at = getResult();
      if (!(at instanceof ArrayType))
        throw new Error(node, "Expecting an array type expression in '"
            + node + "\"");
      node.getIndex().accept(this);
      if (getResult() != tf.Int)
        throw new Error(node, "Expecting an int type for the index of '"
            + node + "\"");
      setResult(node, ((ArrayType) at).baseType);
      return false;
    }

    @Override
    public boolean visit(final ArrayCreation node) {
      final Type t = convertType(node, node.getType());
      for (final Object o : node.dimensions()) {
        ((Expression) o).accept(this);
        if (getResult() != tf.Int)
          throw new Error(node,
              "Expecting an int type expression for the array length in '"
                  + node + "'");
      }
      if (node.getInitializer() != null) {
        final BaseType bt = ((ArrayType) t).baseType;
        final List<?> es = node.getInitializer().expressions();
        for (int i = 0; i < es.size(); i++) {
          ((Expression) es.get(i)).accept(this);
          final Type et = getResult();
          if (!(et == bt
                  || ((et instanceof NullType) && (bt instanceof NonPrimitiveType))))
            throw new Error(node, "Type mismatch in array initializer element "
                + i + " in '" + node + "': " + bt + " : " + et);
        }
      }
      setResult(node, t);
      return false;
    }

    @Override
    public boolean visit(final ClassInstanceCreation node) {
      final Type t = convertType(node, node.getType());
      if (!(t instanceof ClassType))
        throw new Error(node, "Expecting a class type in '" + node + "'");
      setResult(node, t);
      return false;
    }

    @Override
    public boolean visit(final ConditionalExpression node) {
      node.getExpression().accept(this);
      if (getResult() != tf.Boolean)
        throw new Error(node,
            "Expecting a boolean type expression as the condition in '" + node
                + "\"");
      node.getThenExpression().accept(this);
      final Type tt = getResult();
      node.getElseExpression().accept(this);
      final Type et = getResult();
      final Type result;
      if (tt == et && tt != tf.Void)
        result = tt;
      else if ((tt instanceof NullType) && (et instanceof NonPrimitiveType))
        result = et;
      else if ((et instanceof NullType) && (tt instanceof NonPrimitiveType))
        result = tt;
      else
        throw new Error(node, "Type mismatch for conditional expression '"
            + node + "\": " + tt + " : " + et);
      setResult(node, result);
      return false;
    }

    @Override
    public boolean visit(final DoStatement node) {
      node.getBody().accept(this);
      node.getExpression().accept(this);
      if (getResult() != tf.Boolean)
        throw new Error(node,
            "Expecting a boolean type expression as the condition of a while-statement: \""
                + node.getExpression() + "\"");
      return false;
    }

    @Override
    public boolean visit(final FieldAccess node) {
      node.getExpression().accept(this);
      final Type t = getResult();
      final String f = node.getName().getIdentifier();
      if (!(t instanceof ClassType)
          || !((ClassType) t).fieldTypeMap.containsKey(f))
        throw new Error(node, "Unresolvable field \"" + f + "\" in \"" + node
            + "\"");
      setResult(node, ((ClassType) t).fieldTypeMap.get(f));
      return false;
    }

    @Override
    public boolean visit(final ForStatement node) {
      for (final Object o : node.initializers()) {
        ((Expression) o).accept(this);
        getResult();
      }
      if (node.getExpression() != null) {
        node.getExpression().accept(this);
        if (getResult() != tf.Boolean)
          throw new Error(node,
              "Expecting a boolean type expression as the condition of a for-statement: \""
                  + node.getExpression() + "\"");
      }
      for (final Object o : node.updaters()) {
        ((Expression) o).accept(this);
        getResult();
      }
      node.getBody().accept(this);
      return false;
    }

    @Override
    public boolean visit(final NullLiteral node) {
      setResult(node, tf.Null);
      return false;
    }

    @Override
    public boolean visit(final PostfixExpression node) {
      node.getOperand().accept(this);
      final Type t = getResult();
      if (t != this.tf.Int) {
        throw new Error(node,
            "Expecting an int type expression as the operand of \'"
                + node.getOperator() + "\': \"" + node.getOperand() + "\"");
      }
      // no need to set the type result for postfix expressions since
      // postfix expressions in StaticJava are statements,
      // i.e., they are evaluated for their side-effects.
      return false;
    }

  }

  /**
   * Type checks an ExtendedStaticJava {@link CompilationUnit} with the given
   * {@link SymbolTable} and the given {@link TypeFactory}. It also
   * resolves {@link MethodInvocation} of library call (and put its mapping in
   * the {@link SymbolTable}).
   * 
   * @param tf
   *          The {@link TypeFactory}.
   * @param cu
   *          The StaticJava {@link CompilationUnit}.
   * @param symbolTable
   *          The {@link SymbolTable} of the {@link CompilationUnit}
   * @return The {@link TypeTable}.
   * @throws Error
   *           If the type checker encounter type error in the
   *           {@link CompilationUnit}.
   */
  public static @NonNull
  TypeTable check(@NonNull final TypeFactory tf,
      @NonNull final CompilationUnit cu,
      @NonNull final SymbolTable symbolTable) throws Error {
    assert (tf != null) && (cu != null) && (symbolTable != null);

    final Visitor v = new Visitor(tf, symbolTable);
    cu.accept(v);
    final TypeTable result = new TypeTable(v.resultTypeMap,
        v.resultMethodTypeMap);
    v.dispose();
    return result;
  }

  /**
   * Declared as protected to disallow creation of this object outside from the
   * methods of this class.
   */
  protected TypeChecker() {
  }
}
