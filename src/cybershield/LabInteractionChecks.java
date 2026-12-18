package cybershield;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

public final class LabInteractionChecks {
    static <T> T edt(Callable<T> task)throws Exception{
        var f=new FutureTask<>(task);
        SwingUtilities.invokeAndWait(f);
        return f.get();
    }
    static <T> T find(Container root,Class<T> type,String name){
        for(Component c:root.getComponents()){
            if(type.isInstance(c) && (name==null || c instanceof JButton b && name.equals(b.getText())))return type.cast(c);
            if(c instanceof Container group){
                T child=find(group,type,name);
                if(child!=null)return child;
            }
        }
        return null;
    }
    static void click(Container panel,String name)throws Exception{
        edt(()->{var b=find(panel,JButton.class,name);if(!b.isEnabled())throw new AssertionError(name);b.doClick(0);return null;});
    }
    static void await(Container panel,int count)throws Exception{
        for(int i=0;i<100;i++){
            if(edt(()->find(panel,JTable.class,null).getRowCount()==count))return;
            Thread.sleep(50);
        }
        throw new AssertionError("Missing "+count+" results");
    }
    public static void main(String[] args)throws Exception{
        var frame=edt(()->{
            DesktopAppearance.install(false);
            var f=new JFrame();
            f.setContentPane(new ScenarioLab());f.setSize(1100,710);f.setVisible(true);return f;
        });
        try{
            var panel=frame.getContentPane();
            var canvas=edt(()->find(panel,LabCanvas.class,null));
            click(panel,"Fit");click(panel,"+ Node");click(panel,"Undo");
            LabScenarioChecks.check(edt(canvas::count)==8);
            click(panel,"Redo");LabScenarioChecks.check(edt(canvas::count)==9);
            click(panel,"− Node");click(panel,"Duplicate");click(panel,"Advise");await(panel,4);
            int nodes=edt(canvas::count);
            click(panel,"+ Node");
            LabScenarioChecks.check(edt(canvas::count)==nodes);
            click(panel,"Restart");click(panel,"›");
            LabScenarioChecks.check(edt(()->find(panel,JSlider.class,null).getValue())==1);
            click(panel,"Apply selected");click(panel,"Duplicate");click(panel,"Batch");await(panel,2);
            var table=edt(()->find(panel,JTable.class,null));
            LabScenarioChecks.check(edt(()->!table.getValueAt(0,4).equals(table.getValueAt(1,4))));
        }finally{edt(()->{frame.dispose();return null;});}
        System.out.println("Laboratory interaction checks passed.");
    }
}
