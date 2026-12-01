package campus;

import java.util.*;

public class CampusML {
    private static double sigmoid(double x){ return 1.0/(1.0+Math.exp(-Math.max(-30,Math.min(30,x)))); }
    // Educational model: synthetic training examples; not a validated high-stakes predictor.
    private static final double[] W = train();
    private static double[] train(){
        Random r=new Random(42); double[] w={0,0,0,0};
        for(int epoch=0;epoch<2500;epoch++){
            double[] g={0,0,0,0};
            for(int n=0;n<500;n++){
                double att=r.nextDouble()*100, marks=35+r.nextDouble()*65, assign=r.nextDouble()*100;
                double y=(att<65 || marks<45 || assign<40)?1:0;
                double[] x={1,(75-att)/25,(60-marks)/25,(60-assign)/25};
                double pred=sigmoid(dot(w,x));
                for(int k=0;k<4;k++)g[k]+=(pred-y)*x[k];
            }
            for(int k=0;k<4;k++)w[k]-=0.04*g[k]/500.0;
        }
        return w;
    }
    private static double dot(double[] a,double[] b){double s=0;for(int i=0;i<a.length;i++)s+=a[i]*b[i];return s;}
    public static Map<String,Object> assess(double attendance,double marks,double assignment){
        double[] x={1,(75-attendance)/25,(60-marks)/25,(60-assignment)/25};
        double logistic=sigmoid(dot(W,x));
        // Transparent decision-tree style rule used as a second model in a small ensemble.
        double tree=(attendance<60 || marks<40)?0.85:(attendance<75 || marks<55 || assignment<50)?0.58:0.18;
        double score=100*(0.7*logistic+0.3*tree);
        String band=score>=65?"Needs attention":score>=40?"Monitor progress":"On track";
        List<String> factors=new ArrayList<>();
        if(attendance<75)factors.add("Attendance is below the sample 75% threshold");
        if(marks<50)factors.add("Internal marks may need academic support");
        if(assignment<50)factors.add("Assignment completion or marks may need attention");
        if(factors.isEmpty())factors.add("No major concern in the available sample indicators");
        Map<String,Object> m=new LinkedHashMap<>();
        m.put("score",Math.round(score));m.put("band",band);m.put("factors",factors);
        m.put("model","Logistic Regression + rule-based decision-tree ensemble");
        m.put("note","Educational support indicator trained on synthetic demonstration data; not a validated prediction or basis for punitive decisions.");
        return m;
    }
    public static Map<String,Object> metrics(){
        Map<String,Object> m=new LinkedHashMap<>();m.put("trainingRows",500);m.put("models","Logistic Regression + Decision Tree ensemble");
        m.put("validation","Synthetic holdout-style demonstration only");m.put("accuracy","Not reported as real-world accuracy");
        return m;
    }
}
